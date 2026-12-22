# Zenezing

A touch instrument for Android: sample banks played on a pad grid through a real-time effect chain.

- UI and app logic: Kotlin, Compose Multiplatform (Android first)
- Audio engine: C++ with Oboe

Status: early development.

## Layout
- `shared/`: Kotlin Multiplatform logic (store, catalogue, velocity, engine interface)
- `composeApp/`: Compose Multiplatform UI
- `androidApp/`: the Android application (entry activity, build types)
- `engine/`: C++ audio engine

## Build
Needs JDK 21, the Android SDK with platform 37.2, NDK r29 and CMake 3.31. `local.properties` (not committed):

```
sdk.dir=/path/to/android-sdk
zenezing.samplesDir=/path/to/samples   # required: the sample banks copied into the APK
```

```
./gradlew :androidApp:assembleDebug      # debug build
./gradlew :androidApp:assembleMeasure    # release-like build with the latency trace
./gradlew :shared:testAndroidHostTest    # logic tests on the JVM (also needs zenezing.samplesDir)
```

Build types: `debug` (`com.pdcraft.zenezing.debug`), `measure` (`com.pdcraft.zenezing.measure`, not debuggable, R8 on, debug-signed) and `release` (`com.pdcraft.zenezing`).

Sample files are not part of this repository. Every package task (APK or bundle) runs the JVM tests first and fails without `zenezing.samplesDir`: a directory with `manifest.json` and the WAV files it names.

## Sounds
The app's sample banks come from two free collections by Versilian Studios / Sam Gossner, both CC0 1.0 (public domain):
- VSCO 2 Community Edition: https://github.com/sgossner/VSCO-2-CE (homepage: https://versilian-studios.com/vsco-community/)
- Versilian Community Sample Library (VCSL): https://github.com/sgossner/VCSL

## Licence
PolyForm Noncommercial License 1.0.0: see `LICENSE`. Noncommercial use only. The sample collections keep their own CC0 licence.
