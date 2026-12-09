# Pinehaven: Town Builder

A cozy, playable 3D-style town-building simulator for Android. Lay out roads,
place homes, shops, parks, and a power station, then watch Pinehaven grow and
earn income over time. Your town is saved on-device.

## Play

- Pick a building or road from the bottom build bar, then tap an empty tile.
- Drag to pan/orbit the town; pinch to zoom.
- Shops generate coins, homes grow the population, parks improve happiness,
  and a power station accelerates growth.
- Pause or speed up the simulation. The festival button gives a one-time
  council grant; **New Town** resets your saved city.

## Build an installable APK

The Android app is built with Kotlin and Jetpack Compose; its isometric scene
uses an isometric projection with layered 3D-style geometry. The APK is small and
runs offline. Unreal Engine is not part of this project: its proprietary editor
and Android toolchain are not installed in this environment, so this version
uses an Android-native renderer rather than claiming to produce an Unreal build.

Requirements: JDK 17, Android SDK, Gradle 9.3.1+.

```bash
gradle --no-daemon :app:assembleDebug
```

Install `app/build/outputs/apk/debug/app-debug.apk` on an Android device (Android
7.0 / API 24 or newer). The debug APK is signed with Gradle's standard debug
key, so it is directly installable for testing.

GitHub Actions runs the same build for pushes, pull requests, and manual runs.
Open **Actions → Build APK → the latest successful run → Artifacts** and
 download the `pinehaven-debug-apk` artifact. CI artifacts are temporary
(builds are retained for 14 days).
