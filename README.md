# Sort It Right

## Overview

Sort It Right is a mixed-reality recycling experience for PICO headsets. In the player's own room it
breaks down a year of household waste into the materials it is made of (Know it), challenges the
player to sort falling items into the right bins against the clock (Sort it), and shows what each
material becomes once recycled (Reuse it). The interface is available in English and Chinese.

Sort It Right is made to be published on **PICO VibeLab**.

### Features

- **Know it:** a pile of a year's waste stands in the room; tapping it reveals what each material is,
  its share of the pile and a fact about it.
- **Sort it:** six timed levels. Items appear behind the bins and sink slowly; the player grabs each
  one with their hands (point and pinch) or a controller (point and hold the trigger) and drops it
  in a bin. The bins grow from three to all seven waste streams as the levels go on, and each level
  gives up to three stars. A level picker unlocks each level once the one before is cleared.
- **Feedback that teaches:** every wrong drop, and the first right one, explains where the item
  really goes; look-alike items get their own "Tricky one" message.
- **Reuse it:** tapping a glowing bin shows what that material becomes once recycled.
- **Your learnings:** at the end, a note lists what the player put in the wrong bin and where it
  really goes. It belongs to that playthrough and is not stored.
- **Settings, from anywhere:** music, sound effects, an optional immersive sky that replaces the
  room around the player, language (English or Chinese) and quit. Settings are remembered between
  sessions.
- **Spatial audio:** sounds come from the items, bins and pile they belong to.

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
| Android Gradle Plugin | 8.13.2 |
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

- Internet access on the first build: Gradle downloads the PICO Spatial SDK from the public
  Volcengine Maven repository, declared in `settings.gradle.kts`
- JDK 17 or newer, to run the Android Gradle Plugin 8.x (the code itself targets Java 11)
- Android SDK with API level 35
- A PICO headset running PICO OS 6, or the PICO emulator
- Recommended: the PICO CLI (`npm install -g @picoxr/pico-cli`), to run the PICO emulator and install
  the app on a headset or emulator

The app requests no Android permissions.

Create a `local.properties` file in the project root that points to your Android SDK:

```properties
sdk.dir=/path/to/Android/sdk
```

## Build

For testing, build the debug APK:

```bash
./gradlew :app:assembleDebug
```

It is written to `app/build/outputs/apk/debug/app-debug.apk`, signed with the local debug key, and can
be installed straight on a headset or the emulator.

For release, build the release APK:

```bash
./gradlew assembleRelease
```

It is written to `app/build/outputs/apk/release/app-release-unsigned.apk`. The project has no
release signing configuration: the APK is unsigned, and PICO signs it when the app is published.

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
