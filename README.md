# Cubist

Point your phone's camera at a mixed-up Rubik's Cube. Cubist reads the colors, finds about twenty turns that solve it, and shows you each one on a 3D cube.

**[Download the Android app](https://github.com/tycjdev/cubist/releases/latest/download/Cubist.apk)** (1.7 MB, Android 8 or newer). It's free, and it has no internet permission, so your camera pictures never leave your phone.

[How it was built](https://tycj.dev/blog/how-a-phone-solves-a-rubiks-cube/)

![Cubist on a phone, next to a solved cube](preview/cubist.jpg)

## Use it

1. Download `Cubist.apk` on your phone and open it. Android will ask if you want to allow apps from this source, because it doesn't come from the Play Store.
2. Tap **Scan my cube** and line up each side with the grid. Hold still, and it takes the picture by itself.
3. Follow the turns. Press **Next** after each one.

No cube at hand? Tap **Try a random cube**. You can also enter the colors by hand.

## How it works

- **Picture.** It doesn't search for the cube. You line the cube up with a grid, so it already knows where the nine stickers are. It reads 169 dots in each one and takes the middle value, so a shiny spot doesn't spoil the color.
- **Colors.** It compares every sticker with the six center stickers of the same cube, in the same light. Then it finds the best match where each color gets exactly nine stickers.
- **Check.** It makes sure the cube can really exist. If two stickers were mixed up, it tries to find them, fixes them, and shows you which ones it changed.
- **Turns.** It uses the two-phase algorithm by Herbert Kociemba (1992). There is no AI in it.
- **Drawing.** The 3D cube is flat shapes on a normal canvas, with no 3D engine.

In the tests it solves 300 random cubes. The longest answer so far was 22 turns.

## Good to know

- It finds a short answer, not always the shortest one.
- It's for the normal 3x3 cube.
- Very dark rooms and strongly colored lamps make red and orange hard to tell apart. You can correct any sticker by tapping it.

## Build it yourself

Open the folder in [Android Studio](https://developer.android.com/studio) and press Run. From a terminal, with Java 17 or newer and the Android SDK:

```
./gradlew assembleDebug
./gradlew testDebugUnitTest
```

The signing key isn't in this repo, so your own release build will be unsigned.

## Where things are

| File in `app/src/main/java/com/cubist/solver` | What it does |
|---|---|
| `ScanScreen.kt` | The camera, the grid and reading the stickers |
| `ColorSorter.kt` | Which sticker is which color |
| `Cube.kt` | The turns, and checking that a cube is possible |
| `Solver.kt` | Finds the turns |
| `CubeView.kt`, `Geometry.kt` | Draws and turns the 3D cube |
| `SolveScreen.kt`, `EditScreen.kt` | The step-by-step screen, and fixing colors by hand |

Free to use and change under the [MIT license](LICENSE). Rubik's Cube is a trademark of its owner. This project isn't connected to them.
