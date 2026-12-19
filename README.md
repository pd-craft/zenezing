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
zenezing.samplesDir=/path/to/samples   # optional: sample banks copied into the APK
```

```
./gradlew :androidApp:assembleDebug      # debug build
./gradlew :androidApp:assembleMeasure    # release-like build with the latency trace
./gradlew :shared:testAndroidHostTest    # logic tests on the JVM
```

Build types: `debug` (`com.pdcraft.zenezing.debug`), `measure` (`com.pdcraft.zenezing.measure`, not debuggable, R8 on, debug-signed) and `release` (`com.pdcraft.zenezing`).

Sample files are not part of this repository.

## Licence
PolyForm Noncommercial License 1.0.0: see `LICENSE`. Noncommercial use only.
