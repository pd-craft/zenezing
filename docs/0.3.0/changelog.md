---
title: Changelog 0.3.0
---

# Changelog

## 0.3.0 (2026-12-23)

- Your saved Sounds and settings from 0.2.0 are not carried over: the app starts with the built-in Sounds and the default settings. A state file exported in 0.2.0 cannot be imported in 0.3.0.
- Christmas tunes: play a whole tune on the pads, note by note, and its last note starts a celebration with the sleigh and a banner (Christmas theme). Seven tunes count: Jingle Bells (its verse and its refrain), We Wish You a Merry Christmas, O Come, All Ye Faithful and three Hungarian songs. The rhythm does not matter, and any key the pads reach works. The two drum kits, Fun Kit and Jingle Kit, have no notes, so tunes do not work on them.
- Every celebration sets the snow back, and the next one comes 120 hits later, whichever started it.
- The built-in Sounds are now Tubular Glockenspiel (the one you hear first), Grand Piano, Fun Kit and Dan Tranh, each with its own settings and gestures; Dan Tranh's left and right gestures bend the pitch. Recorders, Cello Section and Hand Chimes are still instruments you can pick, but they are no longer built-in Sounds.
- Tubular Glockenspiel moved up three pads: each row now plays the sounds the row below played before, and the bottom row plays its lowest recording tuned down.
- Dan Tranh has new recordings for its soft, medium and loud layers.
- New instrument: Strumstick.
- By default the loud samples now start at 105 instead of 86, so the medium samples play over more of the range.
- Fixed: sound breaks caused by system interrupts on the phone's first CPU core. The sound now runs on the other cores.
- Settings and Sounds are now saved in one file, and Export state and Import state use that same file.
