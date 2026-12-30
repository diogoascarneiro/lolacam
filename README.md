# lolacam

An Android camera app for shooting photos and video with old film looks, in the style of Old Roll.

- 16 live film filters on the camera preview, and the app remembers the last one you used
- Live grain, vignette, dust and scratches, light leaks and frames on the preview
- Front and rear camera
- Photo and video, with the look baked into both
- Press and hold the preview to see the original
- Save your own looks as presets
- Rule-of-thirds grid and an optional tilt level
- Tap to focus, brightness, pinch zoom, flash and self-timer
- Photos save by themselves with the look on, and the clean original is kept so any shot can be edited again
- Editor with filter intensity, grain, vignette, dust, leaks, Polaroid and 35mm frames, date stamp, crop and rotate
- Import photos from the gallery and edit them the same way
- Saves to `Pictures/lolacam` and `Movies/lolacam`
- Built-in library to view, play, edit, share and delete your shots
- Works in portrait and landscape

## Build

Open the folder in Android Studio, let Gradle sync, and run on a device with Android 10 or newer.

Or build from the command line:

```
gradlew assembleDebug
```

See `HANDOVER.md` for the current status and what still needs testing on a device.

## Tech

Kotlin, Jetpack Compose, CameraX, Media3 Transformer. Photo effects are drawn with Android `Canvas` and `ColorMatrix`; video uses a color matrix and an overlay in Media3, so no native code is needed.
