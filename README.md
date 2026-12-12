# lolacam

An Android camera app for shooting photos with old film looks, in the style of Old Roll.

- Live film filters on the camera preview (Gold 200, Fuji C, Portra, Cine, Faded, B&W)
- Rule-of-thirds grid
- Optional tilt level, with a line that turns green when the phone is flat
- Editor with filter intensity, grain, light leaks, polaroid and 35mm frames, crop and rotate
- Import photos from the gallery and edit them the same way
- Saves to `Pictures/lolacam`

## Build

Open the folder in Android Studio, let Gradle sync, and run on a device with Android 10 or newer.

Or build from the command line:

```
gradlew assembleDebug
```

## Tech

Kotlin, Jetpack Compose, CameraX. Image effects are drawn with Android `Canvas` and `ColorMatrix`, so no native code is needed.
