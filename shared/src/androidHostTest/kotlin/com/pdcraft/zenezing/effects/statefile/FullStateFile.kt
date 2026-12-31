package com.pdcraft.zenezing.effects.statefile

/**
 * A state file of version 2 with every key and no value at its default, as a build that wrote version 2 left it on a phone. Phones hold
 * such files: a key or value in it is never renamed or removed here. A new setting, row or Sound value is added to it.
 */
internal val FULL_STATE_FILE: String =
    """
    {
      "format": "zenezing-state",
      "version": 2,
      "settings": {
        "play.velocity_max": 110, "play.velocity_min": 25, "play.layer_medium_from": 30, "play.layer_loud_from": 100,
        "play.pad_layout": "wicki_full", "play.piano_view": "two_rows", "play.gesture_span": "long", "play.demo_played": true,
        "app.language": "hu",
        "look.theme": "light", "look.note_labels": true, "look.slide_effect": "crosshair", "look.animation_hz": 90,
        "look.show_fx_tabs": false, "look.show_pro": true,
        "festive.pad_shape": "pop", "festive.form_in_ms": 350, "festive.form_out_ms": 2400, "festive.form_hits": 7,
        "festive.sparkles": true, "festive.snow_full_screen": true, "festive.snow_mode": "hits_and_background",
        "festive.stage_background": "drawn",
        "debug.cpu_readout": true
      },
      "phoneRows": { "output.lowcut": "on", "output.limiter": "minus_3_db" },
      "presets": {
        "activeId": "own-1",
        "presets": [
          {
            "id": "factory-cello",
            "pinned": false,
            "bank": "piano",
            "rows": {
              "delay.time": 408, "delay.feedback": 22.5, "delay.mix": 27.5, "delay.tone": 31,
              "delay.mode": "ping_pong", "reverb.size": 38.5, "reverb.decay": 12.75,
              "reverb.predelay": 137.75, "reverb.tone": 49.5, "reverb.mix": 53.25, "shimmer.amount": 57,
              "filter.cutoff": 13511.25, "filter.resonance": 64.5, "filter.mode": "swell",
              "distortion.drive": 21.75, "distortion.tone": 25.5, "distortion.mix": 29.25,
              "master.volume": -43.75, "chorus.rate": 2, "chorus.depth": 40.25, "chorus.mix": 44,
              "lofi.wobble": 47.75, "lofi.noise": 51.5, "lofi.tone": 55, "eq.in.bass": 2, "eq.in.mid": 3,
              "eq.in.treble": 4, "eq.out.bass": 4.75, "eq.out.mid": -6.25, "eq.out.treble": -5.5,
              "compressor.amount": 31, "compressor.attack": 35.25, "compressor.release": 396.25,
              "input.volume_min": -26.5, "input.volume_max": -24.75, "input.damping": 4,
              "input.damping_curve": "fade", "input.choke": 691.5, "input.pad_buses": "bus_4"
            },
            "visibleFxTabs": ["instrument", "shape", "gestures", "pitch", "input", "filter"],
            "pitch": { "transpose": -5, "octave": 1, "fineTuneCents": 37 },
            "gestures": {
              "up": { "target": "magic", "reverse": false, "amount": 62.5, "release": "off" },
              "down": { "target": "pitch_bend", "reverse": true, "amount": 7.5, "release": 150 },
              "left": { "target": "tone", "reverse": false, "amount": 25, "release": "hold" },
              "right": { "target": "off", "reverse": false, "amount": 50, "release": 600 }
            },
            "macros": { "space": 0.25, "magic": 0.5, "crunch": 0.75, "tone": 1 },
            "macroStrengths": {
              "input": 5, "filter": 12.25, "input_eq": 19.5, "lofi": 26.75, "distortion": 34, "delay": 41.25, "chorus": 48.5,
              "shimmer": 55.75, "reverb": 63, "output_eq": 70.25, "compressor": 77.5, "output": 84.75
            }
          },
          {
            "id": "own-1",
            "nameText": "My \"bells\"",
            "pinned": true,
            "bank": "hand-chimes",
            "rows": {
              "delay.time": 706.5, "delay.feedback": 36.75, "delay.mix": 42.5, "delay.tone": 46,
              "delay.mode": "ping_pong", "reverb.size": 53.5, "reverb.decay": 17.25,
              "reverb.predelay": 182.75, "reverb.tone": 64.5, "reverb.mix": 68.25, "shimmer.amount": 72,
              "filter.cutoff": 16751.25, "filter.resonance": 79.5, "filter.mode": "manual",
              "distortion.drive": 36.75, "distortion.tone": 40.5, "distortion.mix": 44.25,
              "master.volume": -31.75, "chorus.rate": 2.75, "chorus.depth": 55.25, "chorus.mix": 59,
              "lofi.wobble": 62.75, "lofi.noise": 66.5, "lofi.tone": 70, "eq.in.bass": 5.75, "eq.in.mid": 6.5,
              "eq.in.treble": 7.5, "eq.out.bass": 8.5, "eq.out.mid": -2.75, "eq.out.treble": -1.75,
              "compressor.amount": 46, "compressor.attack": 50.25, "compressor.release": 543.25,
              "input.volume_min": -19, "input.volume_max": -17, "input.damping": 5.25,
              "input.damping_curve": "hold_two_thirds", "input.choke": 868.5, "input.pad_buses": "bus_9"
            },
            "visibleFxTabs": ["input_eq", "lofi", "distortion", "delay", "chorus", "shimmer"],
            "pitch": { "transpose": 4, "octave": -1, "fineTuneCents": -12 },
            "gestures": {
              "up": { "target": "crunch", "reverse": false, "amount": 12.5, "release": 10 },
              "down": { "target": "space", "reverse": false, "amount": 87.5, "release": "off" },
              "left": { "target": "pitch_bend", "reverse": false, "amount": 3.25, "release": "hold" },
              "right": { "target": "magic", "reverse": false, "amount": 1, "release": 45 }
            },
            "macros": { "space": 1, "magic": 0.125, "crunch": 0.375, "tone": 0.625 },
            "macroStrengths": {
              "input": 6, "filter": 13.25, "input_eq": 20.5, "lofi": 27.75, "distortion": 35, "delay": 42.25, "chorus": 49.5,
              "shimmer": 56.75, "reverb": 64, "output_eq": 71.25, "compressor": 78.5, "output": 85.75
            }
          },
          {
            "id": "own-2",
            "nameNumber": 7,
            "pinned": false,
            "bank": "kit-fun",
            "rows": {
              "delay.time": 905.5, "delay.feedback": 46.25, "delay.mix": 52.5, "delay.tone": 56,
              "delay.mode": "tape", "reverb.size": 63.5, "reverb.decay": 20.25, "reverb.predelay": 212.75,
              "reverb.tone": 74.5, "reverb.mix": 78.25, "shimmer.amount": 82, "filter.cutoff": 18911.25,
              "filter.resonance": 89.5, "filter.mode": "swell", "distortion.drive": 46.75,
              "distortion.tone": 50.5, "distortion.mix": 54.25, "master.volume": -23.75, "chorus.rate": 3,
              "chorus.depth": 65.25, "chorus.mix": 69, "lofi.wobble": 72.75, "lofi.noise": 76.5,
              "lofi.tone": 80, "eq.in.bass": 8, "eq.in.mid": 9, "eq.in.treble": 10, "eq.out.bass": 10.75,
              "eq.out.mid": -0.25, "eq.out.treble": 0.5, "compressor.amount": 56, "compressor.attack": 60,
              "compressor.release": 641.25, "input.volume_min": -13.75, "input.volume_max": -12,
              "input.damping": 6, "input.damping_curve": "hold_third", "input.choke": 986.5,
              "input.pad_buses": "bus_1"
            },
            "visibleFxTabs": ["reverb", "output_eq", "compressor", "output"],
            "pitch": { "transpose": 1, "octave": 1, "fineTuneCents": 50 },
            "gestures": {
              "up": { "target": "off", "reverse": false, "amount": 5, "release": "off" },
              "down": { "target": "tone", "reverse": false, "amount": 99.5, "release": 33 },
              "left": { "target": "space", "reverse": false, "amount": 66, "release": 333 },
              "right": { "target": "pitch_bend", "reverse": true, "amount": 11.75, "release": "off" }
            },
            "macros": { "space": 0.0625, "magic": 1, "crunch": 0.875, "tone": 0.5 },
            "macroStrengths": {
              "input": 7, "filter": 14.25, "input_eq": 21.5, "lofi": 28.75, "distortion": 36, "delay": 43.25, "chorus": 50.5,
              "shimmer": 57.75, "reverb": 65, "output_eq": 72.25, "compressor": 79.5, "output": 86.75
            }
          }
        ]
      }
    }
    """.trimIndent()
