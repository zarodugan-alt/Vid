# Aetherwild: Island Adventure

A third-person Android 3D adventure set on a handcrafted island. The game uses a
custom OpenGL ES 2.0 renderer with a perspective camera, lit 3D terrain, a
walkable character, forests, cottages, a lighthouse, trails, collectibles, and
animated game objects. The island is the shared hub for four playable modes:

- **The Lost Constellation** — explore the island, find eight star shards, and
  bring them to the lighthouse.
- **Skybridge Sprint** — race through eight checkpoints against a 90-second
  clock; save your best time.
- **Relic Rally** — discover five hidden artifacts before time runs out.
- **Wildfire Archery** — turn to aim and land five shots on forest targets.

## Controls

- Use the on-screen left stick to move.
- Drag anywhere in the unobstructed world view to turn and look.
- **Jump** clears terrain; **Ping** briefly points you toward nearby objects;
  the race uses **Dash**, and archery uses **Fire**.
- Tap **Games** to switch modes. Best results are saved on the device.

## Build / install

The project targets Android 7.0 / API 24 and newer. GitHub Actions builds a
debug-signed, directly installable APK on pushes, pull requests, and manual runs.
Open [Actions → Build APK](https://github.com/zarodugan-alt/Vid/actions), choose
the latest successful run, and download `aetherwild-debug-apk`. Unzip it and
install `app-debug.apk` on your device. CI artifacts are retained for 14 days.

Requirements for a local build: JDK 17, Android SDK, and Gradle 9.3.1+.

```bash
gradle --no-daemon :app:assembleDebug
```

The APK is a native Android/OpenGL ES game, not an Unreal Engine project. The
3D world and character are procedurally assembled by the project itself, so no
external proprietary game-engine installation is required.
