# Aetherwild — Island Games

A touch-first Android 3D adventure powered by **Babylon.js 9**, packaged in a
native Android WebView so the entire island and engine ship inside the APK and
run offline. The renderer uses WebGL, a lit sculpted height-field, atmospheric
fog, a shadowed third-person camera, water, forests, a detailed traveler model,
a coastal village, a working lighthouse, and collectible 3D world props.

Four games share the same open island:

- **The Lost Constellation:** find eight star-shards and restore the lighthouse.
- **Skybridge Sprint:** pass eight glowing gates before the 90-second timer ends;
  your best time is saved.
- **Relic Rally:** recover five hidden relics before time runs out.
- **Wildfire Archery:** turn to aim and hit five woodland targets.

## Controls

- Use the left touch stick to move.
- Drag the open 3D view to orbit/look around; pinch to zoom.
- **Jump** clears the terrain. **Ping** points toward nearby objects. **Dash** is
  available in the sprint; **Fire** is used at the archery range.
- Select **Games** to switch activities. Best scores persist on-device.

## APK

The GitHub Actions workflow builds a debug-signed installable APK for Android
7.0/API 24 or later. From **Actions → Build Aetherwild APK**, download the
`aetherwild-debug-apk` artifact, unzip it, and install `app-debug.apk`. Builds
are retained for 14 days. Babylon.js is bundled locally under the Apache 2.0
license; no web server or network access is needed to play.

To build locally, use JDK 17, Android SDK, and Gradle 9.3.1+:

```bash
gradle --no-daemon :app:assembleDebug
```
