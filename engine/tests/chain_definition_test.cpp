#include <gtest/gtest.h>

#include <cstring>
#include <iterator>
#include <memory>
#include <vector>

#include "chain/chain_definition.h"
#include "dsp/chorus.h"
#include "dsp/distortion.h"
#include "dsp/echo.h"
#include "dsp/lofi.h"
#include "dsp/mixer_kernel.h"
#include "dsp/resonator.h"
#include "dsp/reverb.h"

namespace zenezing {
namespace {

using chain::EngineParameter;

int32_t id(EngineParameter parameter, int32_t lane = 0) {
    return chain::kernel_parameter(static_cast<int32_t>(parameter), lane);
}

const BusDefinition& bus(int32_t index) { return chain::definition().buses[index]; }
const EffectDefinition& master(int32_t position) { return bus(chain::kOutputBus).effects[position]; }

// The output bus's only effect of `kind`.
const EffectDefinition& master_only(EffectKind kind) {
    const BusDefinition& output = bus(chain::kOutputBus);
    int32_t found = -1;
    for (int32_t e = 0; e < output.effect_count; e++)
        if (output.effects[e].kind == kind) {
            EXPECT_EQ(-1, found) << "a second effect of kind " << static_cast<int32_t>(kind);
            found = e;
        }
    EXPECT_NE(-1, found) << "no effect of kind " << static_cast<int32_t>(kind);
    return output.effects[found < 0 ? 0 : found];
}

void expect_slot(const EffectDefinition& effect, int32_t slot, EngineParameter parameter, int32_t lane = 0) {
    ASSERT_LT(slot, effect.parameter_count) << "kind " << static_cast<int32_t>(effect.kind);
    EXPECT_EQ(id(parameter, lane), effect.parameters[slot])
        << "kind " << static_cast<int32_t>(effect.kind) << " slot " << slot << " parameter " << static_cast<int32_t>(parameter);
}

std::unique_ptr<MixerKernel> created() {
    auto kernel = std::make_unique<MixerKernel>();
    EXPECT_TRUE(kernel->create(chain::definition()));
    return kernel;
}

TEST(ChainDefinition, KernelAcceptsIt) {
    const MixerDefinition& definition = chain::definition();
    EXPECT_EQ(chain::kPadCount + 1, definition.bus_count);
    EXPECT_EQ(chain::kPadCount, chain::kOutputBus);
    EXPECT_TRUE(bus(chain::kOutputBus).is_output);
    created();
}

// The plan's master order; the Input EQ at the chain's start and the Output EQ after the Reverb hold their own rows.
TEST(ChainDefinition, OutputBusHoldsTheExpectedOrder) {
    const EffectKind expected[] = {EffectKind::Attenuation, EffectKind::ThreeBandEq, EffectKind::LoFi,
                                   EffectKind::Distortion,  EffectKind::Echo,        EffectKind::Chorus,
                                   EffectKind::PitchShifter, EffectKind::Resonator,  EffectKind::Reverb,
                                   EffectKind::ThreeBandEq, EffectKind::Compressor,  EffectKind::DuckVolume};
    const BusDefinition& output = bus(chain::kOutputBus);
    ASSERT_EQ(static_cast<int32_t>(std::size(expected)), output.effect_count);
    for (int32_t e = 0; e < output.effect_count; e++) EXPECT_EQ(expected[e], output.effects[e].kind) << "position " << e;
    const EngineParameter input_eq[] = {EngineParameter::InputEqBass, EngineParameter::InputEqMid,
                                        EngineParameter::InputEqTreble};
    const EngineParameter output_eq[] = {EngineParameter::OutputEqBass, EngineParameter::OutputEqMid,
                                         EngineParameter::OutputEqTreble};
    for (int32_t band = 0; band < 3; band++) {
        expect_slot(master(1), band, input_eq[band]);
        expect_slot(master(9), band, output_eq[band]);
    }
}

// Each pad bus k: Attenuation, pitch slot, Lowpass and Distortion (no DuckVolume) on lane k, into the output.
TEST(ChainDefinition, PadBusesHoldTheirLanes) {
    const EffectKind expected[] = {EffectKind::Attenuation, EffectKind::PitchShifter, EffectKind::Lowpass,
                                   EffectKind::Distortion};
    for (int32_t pad = 0; pad < chain::kPadCount; pad++) {
        const BusDefinition& b = bus(pad);
        EXPECT_EQ(chain::kOutputBus, b.parent) << "pad " << pad;
        ASSERT_EQ(static_cast<int32_t>(std::size(expected)), b.effect_count) << "pad " << pad;
        for (int32_t e = 0; e < b.effect_count; e++)
            EXPECT_EQ(expected[e], b.effects[e].kind) << "pad " << pad << " effect " << e;
        expect_slot(b.effects[2], 0, EngineParameter::FilterCutoff, pad);
        expect_slot(b.effects[2], 1, EngineParameter::FilterResonance, pad);
        expect_slot(b.effects[3], kDistortionDriveSlot, EngineParameter::DistortionDrive, pad);
    }
}

// The kernel reads effects by slot and a few parameters by role: each engine parameter sits where the kernel reads it.
TEST(ChainDefinition, KernelSlotsMatchTheParameters) {
    const EffectDefinition& echo = master_only(EffectKind::Echo);
    expect_slot(echo, kEchoDelaySlot, EngineParameter::DelayTime);
    expect_slot(echo, kEchoFeedbackSlot, EngineParameter::DelayFeedback);
    expect_slot(echo, kEchoWetSlot, EngineParameter::DelayMix);
    expect_slot(echo, kEchoToneSlot, EngineParameter::DelayTone);
    expect_slot(echo, kEchoModeSlot, EngineParameter::DelayMode);
    const EffectDefinition& chorus = master_only(EffectKind::Chorus);
    expect_slot(chorus, kChorusRateSlot, EngineParameter::ChorusRate);
    expect_slot(chorus, kChorusDepthSlot, EngineParameter::ChorusDepth);
    expect_slot(chorus, kChorusMixSlot, EngineParameter::ChorusMix);
    const EffectDefinition& reverb = master_only(EffectKind::Reverb);
    expect_slot(reverb, kReverbSizeSlot, EngineParameter::ReverbSize);
    expect_slot(reverb, kReverbDecaySlot, EngineParameter::ReverbDecay);
    expect_slot(reverb, kReverbPreDelaySlot, EngineParameter::ReverbPreDelay);
    expect_slot(reverb, kReverbToneSlot, EngineParameter::ReverbTone);
    expect_slot(reverb, kReverbMixSlot, EngineParameter::ReverbMix);
    expect_slot(reverb, kReverbFreezeSlot, EngineParameter::ReverbFreeze);
    expect_slot(reverb, kReverbShimmerSlot, EngineParameter::ShimmerAmount);
    const EffectDefinition& resonator = master_only(EffectKind::Resonator);
    EXPECT_EQ(kResonatorTuneSlot + kResonatorCount, resonator.parameter_count);
    expect_slot(resonator, kResonatorAmountSlot, EngineParameter::ResonatorAmount);
    expect_slot(resonator, kResonatorDecaySlot, EngineParameter::ResonatorDecay);
    for (int32_t r = 0; r < kResonatorCount; r++)
        expect_slot(resonator, kResonatorTuneSlot + r, EngineParameter::ResonatorTune, r);
    const EffectDefinition& lofi = master_only(EffectKind::LoFi);
    expect_slot(lofi, 0, EngineParameter::LoFiWobble);
    expect_slot(lofi, kLoFiNoiseSlot, EngineParameter::LoFiNoise);
    expect_slot(lofi, kLoFiToneSlot, EngineParameter::LoFiTone);
    // Every Distortion (each pad and the output bus) shares one Tone and one Mix.
    for (int32_t b = 0; b < chain::definition().bus_count; b++)
        for (int32_t e = 0; e < bus(b).effect_count; e++)
            if (bus(b).effects[e].kind == EffectKind::Distortion) {
                expect_slot(bus(b).effects[e], kDistortionToneSlot, EngineParameter::DistortionTone);
                expect_slot(bus(b).effects[e], kDistortionMixSlot, EngineParameter::DistortionMix);
            }
    const MixerDefinition& definition = chain::definition();
    EXPECT_EQ(id(EngineParameter::FilterResonance, 0), definition.shared_lowpass_resonance);
    EXPECT_EQ(id(EngineParameter::FilterSwell), definition.swell);
    EXPECT_EQ(id(EngineParameter::LoFiWobble), definition.wobble);
    EXPECT_EQ(id(EngineParameter::LowCut), definition.low_cut);
    EXPECT_EQ(id(EngineParameter::Limiter), definition.limiter);
    EXPECT_EQ(id(EngineParameter::Damping), definition.damping);
    EXPECT_EQ(id(EngineParameter::Choke), definition.choke);
    EXPECT_EQ(id(EngineParameter::PadBuses), definition.pad_buses);
    EXPECT_EQ(id(EngineParameter::DampingCurve), definition.damping_curve);
}

// The Compressor card's stage is the output bus's DuckVolume (slots: 0 threshold, 1 ratio, 2 attack, 3 release,
// 4 make-up, 6 sidechain mix); the old Compressor effect before it holds none of the card's parameters.
TEST(ChainDefinition, CompressorAmountDrivesTheMasterDuckVolume) {
    const EffectDefinition& duck = master(11);
    ASSERT_EQ(EffectKind::DuckVolume, duck.kind);
    expect_slot(duck, 0, EngineParameter::CompressorThreshold);
    expect_slot(duck, 1, EngineParameter::CompressorRatio);
    expect_slot(duck, 2, EngineParameter::CompressorAttack);
    expect_slot(duck, 3, EngineParameter::CompressorRelease);
    expect_slot(duck, 4, EngineParameter::CompressorMakeup);
    expect_slot(duck, 6, EngineParameter::CompressorSidechain);
    const EffectDefinition& old = master(10);
    ASSERT_EQ(EffectKind::Compressor, old.kind);
    for (int32_t slot = 0; slot < old.parameter_count; slot++)
        for (int32_t p = 0; p < chain::kEngineParameterCount; p++)
            EXPECT_NE(chain::kernel_parameter(p, 0), old.parameters[slot]) << "old Compressor slot " << slot;
}

// A created kernel holds every lane of every engine parameter at the catalogue default in engine units: Percent rows
// as fractions, Resonance 0 % as Q 1, the Compressor at Amount 0 (threshold 0 dB, ratio 1), its times in seconds,
// Damping and Choke Off (0), the Damping curve holding a third, the Resonator untuned (0 Hz) until a bank tunes it.
TEST(ChainDefinition, FirstStartEqualsTheCatalogueDefaults) {
    struct Start {
        EngineParameter parameter;
        float value;
    };
    const Start starts[] = {
        {EngineParameter::DelayTime, 500.0f},         {EngineParameter::DelayFeedback, .5f},
        {EngineParameter::DelayMix, 0.0f},            {EngineParameter::DelayTone, 1.0f},
        {EngineParameter::DelayMode, 0.0f},           {EngineParameter::ReverbSize, .5f},
        {EngineParameter::ReverbDecay, 2.0f},         {EngineParameter::ReverbPreDelay, 20.0f},
        {EngineParameter::ReverbTone, 1.0f},          {EngineParameter::ReverbMix, 0.0f},
        {EngineParameter::ReverbFreeze, 0.0f},        {EngineParameter::ShimmerAmount, 0.0f},
        {EngineParameter::FilterCutoff, 22000.0f},    {EngineParameter::FilterResonance, 1.0f},
        {EngineParameter::FilterSwell, 0.0f},         {EngineParameter::DistortionDrive, 0.0f},
        {EngineParameter::DistortionTone, 1.0f},      {EngineParameter::DistortionMix, 1.0f},
        {EngineParameter::MasterVolume, 2.0f},        {EngineParameter::ResonatorAmount, 0.0f},
        {EngineParameter::ResonatorDecay, 4.0f},      {EngineParameter::ChorusRate, .8f},
        {EngineParameter::ChorusDepth, .5f},          {EngineParameter::ChorusMix, 0.0f},
        {EngineParameter::LoFiWobble, 0.0f},          {EngineParameter::LoFiNoise, 0.0f},
        {EngineParameter::LoFiTone, 1.0f},            {EngineParameter::InputEqBass, 0.0f},
        {EngineParameter::InputEqMid, 0.0f},          {EngineParameter::InputEqTreble, 0.0f},
        {EngineParameter::OutputEqBass, 0.0f},        {EngineParameter::OutputEqMid, 0.0f},
        {EngineParameter::OutputEqTreble, 6.0f},      {EngineParameter::CompressorThreshold, 0.0f},
        {EngineParameter::CompressorRatio, 1.0f},     {EngineParameter::CompressorMakeup, 0.0f},
        {EngineParameter::CompressorSidechain, 0.0f}, {EngineParameter::CompressorAttack, .01f},
        {EngineParameter::CompressorRelease, .15f},   {EngineParameter::LowCut, 0.0f},
        {EngineParameter::Limiter, 2.0f},             {EngineParameter::Damping, 0.0f},
        {EngineParameter::Choke, 0.0f},               {EngineParameter::ResonatorTune, 0.0f},
        {EngineParameter::MasterPitchShift, 1.0f},    {EngineParameter::MasterFineTune, 1.0f},
        {EngineParameter::PadBuses, 1.0f},            {EngineParameter::DampingCurve, 1.0f},
    };
    ASSERT_EQ(chain::kEngineParameterCount, static_cast<int32_t>(std::size(starts))) << "one expected start per parameter";
    std::unique_ptr<MixerKernel> kernel = created();
    for (const Start& start : starts) {
        int32_t lanes = chain::lane_count(static_cast<int32_t>(start.parameter));
        EXPECT_GE(lanes, 1);
        for (int32_t lane = 0; lane < lanes; lane++)
            EXPECT_EQ(start.value, kernel->parameter(id(start.parameter, lane)))
                << "parameter " << static_cast<int32_t>(start.parameter) << " lane " << lane;
    }
}

// The old pad rest (3.7 kHz) and the mixer asset's 5 kHz never start the engine: every Lowpass starts open (at or
// above the kernel's 20 kHz skip), and no start value anywhere is either number.
TEST(ChainDefinition, NoCutoffStartsClosed) {
    const MixerDefinition& definition = chain::definition();
    int32_t lowpasses = 0;
    for (int32_t b = 0; b < definition.bus_count; b++)
        for (int32_t e = 0; e < bus(b).effect_count; e++)
            if (bus(b).effects[e].kind == EffectKind::Lowpass) {
                lowpasses++;
                EXPECT_GE(definition.initial_values[bus(b).effects[e].parameters[0]], 20000.0f) << "bus " << b;
            }
    EXPECT_EQ(chain::kPadCount, lowpasses);
    for (int32_t p = 0; p < definition.parameter_count; p++) {
        EXPECT_NE(3700.0f, definition.initial_values[p]) << "parameter " << p;
        EXPECT_NE(5000.0f, definition.initial_values[p]) << "parameter " << p;
    }
}

// The fingerprint the Kotlin table also holds, recomputed from this side's names, ids, lanes and start values: a
// one-sided edit (a rename, renumber or id swap included) fails here or in the Kotlin twin. The names are the Kotlin
// table's spelling, listed against this side's ids.
TEST(ChainDefinition, FingerprintMatchesTheTable) {
    struct Named {
        const char* name;
        EngineParameter id;
    };
    const Named named[] = {
        {"DELAY_TIME", EngineParameter::DelayTime},
        {"DELAY_FEEDBACK", EngineParameter::DelayFeedback},
        {"DELAY_MIX", EngineParameter::DelayMix},
        {"DELAY_TONE", EngineParameter::DelayTone},
        {"DELAY_MODE", EngineParameter::DelayMode},
        {"REVERB_SIZE", EngineParameter::ReverbSize},
        {"REVERB_DECAY", EngineParameter::ReverbDecay},
        {"REVERB_PRE_DELAY", EngineParameter::ReverbPreDelay},
        {"REVERB_TONE", EngineParameter::ReverbTone},
        {"REVERB_MIX", EngineParameter::ReverbMix},
        {"REVERB_FREEZE", EngineParameter::ReverbFreeze},
        {"SHIMMER_AMOUNT", EngineParameter::ShimmerAmount},
        {"FILTER_CUTOFF", EngineParameter::FilterCutoff},
        {"FILTER_RESONANCE", EngineParameter::FilterResonance},
        {"FILTER_SWELL", EngineParameter::FilterSwell},
        {"DISTORTION_DRIVE", EngineParameter::DistortionDrive},
        {"DISTORTION_TONE", EngineParameter::DistortionTone},
        {"DISTORTION_MIX", EngineParameter::DistortionMix},
        {"MASTER_VOLUME", EngineParameter::MasterVolume},
        {"RESONATOR_AMOUNT", EngineParameter::ResonatorAmount},
        {"RESONATOR_DECAY", EngineParameter::ResonatorDecay},
        {"CHORUS_RATE", EngineParameter::ChorusRate},
        {"CHORUS_DEPTH", EngineParameter::ChorusDepth},
        {"CHORUS_MIX", EngineParameter::ChorusMix},
        {"LOFI_WOBBLE", EngineParameter::LoFiWobble},
        {"LOFI_NOISE", EngineParameter::LoFiNoise},
        {"LOFI_TONE", EngineParameter::LoFiTone},
        {"INPUT_EQ_BASS", EngineParameter::InputEqBass},
        {"INPUT_EQ_MID", EngineParameter::InputEqMid},
        {"INPUT_EQ_TREBLE", EngineParameter::InputEqTreble},
        {"OUTPUT_EQ_BASS", EngineParameter::OutputEqBass},
        {"OUTPUT_EQ_MID", EngineParameter::OutputEqMid},
        {"OUTPUT_EQ_TREBLE", EngineParameter::OutputEqTreble},
        {"COMPRESSOR_THRESHOLD", EngineParameter::CompressorThreshold},
        {"COMPRESSOR_RATIO", EngineParameter::CompressorRatio},
        {"COMPRESSOR_MAKEUP", EngineParameter::CompressorMakeup},
        {"COMPRESSOR_SIDECHAIN", EngineParameter::CompressorSidechain},
        {"COMPRESSOR_ATTACK", EngineParameter::CompressorAttack},
        {"COMPRESSOR_RELEASE", EngineParameter::CompressorRelease},
        {"LOW_CUT", EngineParameter::LowCut},
        {"LIMITER", EngineParameter::Limiter},
        {"DAMPING", EngineParameter::Damping},
        {"CHOKE", EngineParameter::Choke},
        {"RESONATOR_TUNE", EngineParameter::ResonatorTune},
        {"MASTER_PITCH_SHIFT", EngineParameter::MasterPitchShift},
        {"MASTER_FINE_TUNE", EngineParameter::MasterFineTune},
        {"PAD_BUSES", EngineParameter::PadBuses},
        {"DAMPING_CURVE", EngineParameter::DampingCurve},
    };
    std::vector<const char*> names(static_cast<size_t>(chain::kEngineParameterCount), nullptr);
    for (const Named& entry : named) names[static_cast<size_t>(entry.id)] = entry.name;
    uint64_t hash = 0xcbf29ce484222325ull;
    auto byte = [&hash](uint32_t value) {
        hash ^= static_cast<uint64_t>(value & 0xFFu);
        hash *= 0x100000001b3ull;
    };
    auto word = [&byte](int32_t value) {
        for (int32_t shift = 0; shift < 4; shift++) byte(static_cast<uint32_t>(value) >> (8 * shift));
    };
    word(chain::kEngineParameterCount);
    for (int32_t p = 0; p < chain::kEngineParameterCount; p++) {
        const char* name = names[static_cast<size_t>(p)];
        ASSERT_NE(nullptr, name) << "no name for id " << p;
        for (const char* c = name; *c != 0; c++) byte(static_cast<uint32_t>(static_cast<unsigned char>(*c)));
        byte(0);
        float start = chain::definition().initial_values[chain::kernel_parameter(p, 0)];
        int32_t bits;
        std::memcpy(&bits, &start, sizeof bits);
        word(chain::lane_count(p));
        word(bits);
    }
    EXPECT_EQ(chain::kTableFingerprint, hash);
}

TEST(ChainDefinition, LaneLookupRejectsOutOfRange) {
    EXPECT_EQ(kNoParameter, chain::kernel_parameter(-1, 0));
    EXPECT_EQ(kNoParameter, chain::kernel_parameter(chain::kEngineParameterCount, 0));
    EXPECT_EQ(kNoParameter, chain::kernel_parameter(static_cast<int32_t>(EngineParameter::FilterCutoff), chain::kPadCount));
    EXPECT_EQ(kNoParameter, chain::kernel_parameter(static_cast<int32_t>(EngineParameter::MasterVolume), 1));
    EXPECT_EQ(kNoParameter, chain::kernel_parameter(static_cast<int32_t>(EngineParameter::MasterVolume), -1));
    EXPECT_EQ(0, chain::lane_count(-1));
    EXPECT_EQ(chain::kPadCount, chain::lane_count(static_cast<int32_t>(EngineParameter::FilterCutoff)));
}

}  // namespace
}  // namespace zenezing
