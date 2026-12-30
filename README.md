<p align="center">
  <img src="docs/icon.png" alt="lolacam icon: Lola the dog in an instant photo" width="128">
</p>

<h1 align="center">lolacam</h1>

<p align="center">An Android camera app for photos and video with old film looks. Free, no ads.</p>

<p align="center">
  <a href="https://github.com/diogoascarneiro/lolacam/releases/latest"><b>Download the APK</b></a>
</p>

<p align="center">
  <img src="docs/screenshots/camera.jpg" alt="Camera screen" width="24%">
  <img src="docs/screenshots/editor.jpg" alt="Editor with film choices" width="24%">
  <img src="docs/screenshots/frame.jpg" alt="Editor with a Polaroid frame" width="24%">
  <img src="docs/screenshots/library.jpg" alt="Library of saved shots" width="24%">
</p>

<p align="center"><sub>Screenshots from the Android emulator. The room is the emulator's pretend camera.</sub></p>

## Features

**Shooting**

- 16 film looks, plus the original, shown live on the camera
- Grain, vignette, dust, light leaks, Polaroid and 35mm frames, date stamp
- Photo and video, front and rear camera
- Tap to focus, brightness, zoom, flash and self-timer
- Grid and level line
- Press and hold to see the picture without the look

**After the shot**

- Photos save by themselves, so you can keep shooting
- The clean original is kept, so you can change the look later
- Crop, rotate and look strength in the editor
- Import photos from your phone and give them the same looks
- Save your favourite mix as your own look

Shots go to `Pictures/lolacam` and `Movies/lolacam`.

## Install

1. On your phone, open the [latest release](https://github.com/diogoascarneiro/lolacam/releases/latest) and download the `.apk` file.
2. Open the file. If Android asks, allow installs from your browser.
3. Open lolacam and allow the camera. The microphone is only needed for video sound.

You need Android 10 or newer.

This is an early version. It has been tested on the Android emulator, not yet on a real phone.

## Build it yourself

Open the folder in Android Studio and press Run, or use the command line with JDK 17:

```
./gradlew assembleDebug
```

See [AGENTS.md](AGENTS.md) for how the project is laid out and how to work on it, and [HANDOVER.md](HANDOVER.md) for what has been tested.

## Built with

Kotlin, Jetpack Compose, CameraX and Media3. The font is [Hanken Grotesk](licenses/HankenGrotesk-OFL.txt).
