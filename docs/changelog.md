---
title: Changelog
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

## 0.2.0 (2026-12-21)

- Damping now goes past 7 s and Choke past 1 s; the very top of either slider switches it off.
- A Sound saved with Damping or Choke switched off now plays with Damping 4 s and Choke 0.5 s; slide it to the top to switch it off again.
- New Damping curve: a note can fade over the whole Damping time, or hold for a third (the default) or two thirds of it first.
- Volume range per Sound: set how loud the softest and the hardest hit play.
- Settings: choose where the medium and the loud samples start, for every pad.
- Pro view: Output, Instrument, Shape and Gestures can be shown as Quick tabs, and hiding one hides its Quick tab too; the pads are 20 % smaller to leave room for the effects; the button reads just "Pro".
- Christmas look: a new palette, a full moon, new knit seams on the buttons (each favourite in its own colours), and a Stage background to choose: the drawn night sky, a painted village or a moonlit cabin (the default); the sleigh is a smaller black silhouette; the garland flashes a bulb on every hit and runs its lights on every 120th hit.
- A new app icon.
- About links to the privacy policy.
