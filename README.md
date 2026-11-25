# Sort It Right

## Overview

Sort It Right is a mixed-reality recycling experience for PICO headsets. In the player's own room it
breaks down a year of household waste into the materials it is made of (Know it), challenges the
player to sort falling items into the right bins against the clock (Sort it), and shows what each
material becomes once recycled (Reuse it). The interface is available in English and Chinese.

## Tech Stack

### Platform

- **PICO OS 6**
- **App type:** full-space Stage app (`StageStyle.Mixed`): virtual content over the passthrough
  view of the player's room.
- **UI:** 2D panels as SpatialUI attachment panels placed in the 3D scene, plus 3D models, ECS
  entities and spatial audio.

### Language and SDK

- **Kotlin** 2.0.0
- **Jetpack Compose**, through PICO SpatialUI (Compose compiler plugin for Kotlin 2.0.0)
- **PICO Spatial SDK** 6.2.8 (BOM `com.pico.spatial:bom:6.2.8`), modules:
  - `com.pico.spatial.core:core`: ECS entities and components, 3D model loading, materials and
    ShaderGraph materials, animation, spatial audio and the Stage container.
  - `com.pico.spatial.ui:platform`: launch activity and physical length conversion between dp and
    meters.
  - `com.pico.spatial.ui:foundation`: `SpatialView` and its attachment panels, spatial tap and drag
    gestures, hover effects and controller haptics.
  - `com.pico.spatial.ui:design`: `PicoTheme`, text and icon components.

### Build

| | |
|---|---|
| Gradle | 8.13 (wrapper included) |
| Android Gradle Plugin | 8.11.2 |
| Java | 11 (source and target compatibility) |
| compileSdk / minSdk / targetSdk | 35 / 35 / 35 |
| ABI | `arm64-v8a` |

### Content creation tools

- ElevenLabs
- Tripo AI
- Figma Make
- Weavy
- Blender
- OpenAI

## AI Model

Claude Opus 5.5 (Anthropic)

## Requirements and Setup

- PICO Spatial SDK 6.2 installed
- JDK 17 or newer, to run the Android Gradle Plugin 8.x (the code itself targets Java 11)
- Android SDK with API level 35
- A PICO headset running PICO OS 6, or the PICO emulator
- Recommended: the PICO CLI (`npm install -g @picoxr/pico-cli`), to run the PICO emulator and install
  the app on a headset or emulator

Create a `local.properties` file in the project root that points to your Android SDK:

```properties
sdk.dir=/path/to/Android/sdk
```

## Build

```bash
./gradlew :app:assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`. A release build needs its own
signing configuration.

## Project Structure

```
app/src/main/
├── AndroidManifest.xml     Stage declaration (id and Mixed style)
├── assets/
│   ├── audio/              sound effects and the music loop
│   ├── fx/                 ShaderGraph materials (Spatial Editor bundle)
│   ├── models/             glTF models and the pile layout
│   └── textures/           bin labels
├── java/…/vibelab/
│   ├── platform/           application and launch activity
│   ├── theme/              PicoTheme setup and fonts
│   ├── game/               the experience's rules and copy (plain Kotlin)
│   └── content/            the Stage: panels, 3D scene, effects and audio
└── res/                    icons, fonts, launcher icon and themes
```
