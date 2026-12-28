#include "dsp/echo.h"

#include <cstddef>

namespace zenezing {

namespace {

float echo_repeat(EffectState& state, float delayed, int32_t channel, const EchoSetup& setup) noexcept
    [[clang::nonblocking]] {
    float toned = safe(state.history[channel] + setup.tone * (delayed - state.history[channel]));
    state.history[channel] = toned;
    float low = safe(state.history[2 + channel] + setup.low_cut * (toned - state.history[2 + channel]));
    state.history[2 + channel] = low;
    return toned - low;  // high-pass = input − low-pass
}

// A Hermite read of one channel of a stereo ring of `length` frames at any `position` (integer modulo wrap).
float read_hermite(const float* data, double position, int32_t channel, int32_t length) noexcept [[clang::nonblocking]] {
    double floor = std::floor(position);
    int32_t i = ((static_cast<int32_t>(floor) % length) + length) % length;
    int32_t before = i == 0 ? length - 1 : i - 1, after = i + 1 == length ? 0 : i + 1,
            next = after + 1 == length ? 0 : after + 1;
    return hermite(data[before * 2 + channel], data[i * 2 + channel], data[after * 2 + channel],
                   data[next * 2 + channel], static_cast<float>(position - floor));
}

}  // namespace

float echo_tone_coefficient(float tone, float sample_rate) noexcept [[clang::nonblocking]] {
    return tone >= 1.0f
               ? 1.0f
               : one_pole(kEchoToneDarkHz * std::pow(kEchoToneOpenHz / kEchoToneDarkHz, saturate(tone)), sample_rate);
}

float echo_feedback(float value) noexcept [[clang::nonblocking]] { return clamp_f(value, 0.0f, kEchoMaxFeedback); }

double echo_glide(double delay, double target, double coefficient) noexcept [[clang::nonblocking]] {
    return delay + clamp_d((target - delay) * coefficient, -static_cast<double>(kEchoGlideMaxSlope),
                           static_cast<double>(kEchoGlideMaxSlope));
}

EchoSetup echo_coefficients(float delay_ms, float feedback, float dry, float wet, float tone, float ping_pong, bool tape,
                            float last_wow_depth, int32_t line_frames, double phase, int32_t frames, int32_t sample_rate) noexcept
    [[clang::nonblocking]] {
    float rate = static_cast<float>(sample_rate);
    float wow = tape ? (1.0f - ping_pong) * kEchoWowDepthMs * .001f * rate : 0.0f;
    double wow_rate = static_cast<double>(kEchoWowRateHz);
    float wow_start = (last_wow_depth >= 0.0f ? last_wow_depth : wow) *
                      std::sin(2.0f * kPi * static_cast<float>(frac_d(phase * wow_rate)));
    float wow_end = wow * std::sin(2.0f * kPi *
                                   static_cast<float>(frac_d((phase + frames / static_cast<double>(sample_rate)) * wow_rate)));
    EchoSetup setup{};
    setup.target = static_cast<double>(clamp_f(delay_ms * .001f * rate, static_cast<float>(kHermiteMinDelayFrames),
                                               static_cast<float>(line_frames - kHermiteMinDelayFrames)));
    setup.glide = 1.0 - std::exp(-1.0 / static_cast<double>(rate * kEchoGlideSeconds));
    setup.jump = static_cast<double>(kEchoJumpMs) * .001 * sample_rate;
    setup.feedback = echo_feedback(feedback);
    setup.tone = echo_tone_coefficient(tone, rate);
    setup.low_cut = one_pole(kEchoLowCutHz, rate);
    setup.dry = saturate(dry);
    setup.wet = saturate(wet) * kWetHeadroom;
    setup.wow_depth = wow;
    setup.wow = wow_start;
    setup.wow_step = (wow_end - wow_start) / static_cast<float>(frames > 1 ? frames : 1);
    setup.fade_step = 1.0f / (kEchoJumpFadeMs * .001f * rate);
    setup.ping_pong = ping_pong;
    setup.line_frames = line_frames;
    return setup;
}

void echo_frame(EffectState& state, EchoSetup& setup, float left, float right, float& out_left, float& out_right) noexcept
    [[clang::nonblocking]] {
    if (state.fade > 0.0f) {
        state.fade = max_f(0.0f, state.fade - setup.fade_step);
    } else if (std::fabs(setup.target - state.delay) > setup.jump) {
        state.fade_delay = state.delay;
        state.delay = setup.target;
        state.fade = 1.0f;
    } else {
        state.delay = echo_glide(state.delay, setup.target, setup.glide);
    }
    double wow = static_cast<double>(setup.wow);
    setup.wow += setup.wow_step;
    int32_t line_frames = setup.line_frames;
    double low = kHermiteMinDelayFrames, high = line_frames - kHermiteMinDelayFrames;
    double position = state.write - clamp_d(state.delay + wow, low, high);
    float delayed_left = read_hermite(state.memory, position, 0, line_frames);
    float delayed_right = read_hermite(state.memory, position, 1, line_frames);
    if (state.fade > 0.0f) {
        double old = state.write - clamp_d(state.fade_delay + wow, low, high);
        float weight = smooth(state.fade);
        delayed_left = lerp(delayed_left, read_hermite(state.memory, old, 0, line_frames), weight);
        delayed_right = lerp(delayed_right, read_hermite(state.memory, old, 1, line_frames), weight);
    }
    float repeat_left = echo_repeat(state, delayed_left, 0, setup);
    float repeat_right = echo_repeat(state, delayed_right, 1, setup);
    float line_left = lerp(left, (left + right) * .5f, setup.ping_pong) +
                      setup.feedback * lerp(repeat_left, repeat_right, setup.ping_pong);
    float line_right = right * (1.0f - setup.ping_pong) + setup.feedback * lerp(repeat_right, repeat_left, setup.ping_pong);
    const ptrdiff_t write_offset = static_cast<ptrdiff_t>(state.write) * 2;
    state.memory[write_offset] = echo_saturate(safe(line_left));
    state.memory[write_offset + 1] = echo_saturate(safe(line_right));
    out_left = left * setup.dry + repeat_left * setup.wet;
    out_right = right * setup.dry + repeat_right * setup.wet;
}

}  // namespace zenezing
