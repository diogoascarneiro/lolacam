# Handover

lolacam is an Android camera app for shooting photos with old film looks, inspired by Old Roll.
It is a personal project, free and with no ads.

Stack: Kotlin, Jetpack Compose, CameraX, min SDK 29 (Android 10).

## What works today

| Area | Status |
|---|---|
| Rear camera with live film filter on the preview | Works |
| Filters: Original, Gold 200, Fuji C, Portra, Cine, Faded, B&W | Works |
| Rule-of-thirds grid, toggle in the top bar, on by default | Works |
| Optional tilt level: toggle off by default, sensor only runs while on, line turns green within 1.5 degrees of flat | Built, toggle not tested on a device |
| Shutter opens the editor with the chosen filter | Works |
| Editor: filter intensity slider | Works |
| Save to `Pictures/lolacam` | Works |
| Dalmatian app icon with blue eyes | Works, drawn by hand as a vector (rough) |

## Planned features

Not built yet, in the order they came up.

| Feature | Notes |
|---|---|
| Date stamp on photos | Orange digits, like a film camera date back. Old Roll has this |
| Dust and scratches overlay | Random specks and hairlines over the photo |
| Vignette | Darkened corners, adjustable |
| Grain applied to the live preview | Grain is only visible in the editor today |
| Light leaks on the live preview | Leaks are only applied after shooting |
| Frames on the live preview | Polaroid and 35mm are chosen in the editor today |
| Front camera | The app only uses the rear camera now |
| Video support | Would need a different capture and render pipeline |
| More film stocks | Other stocks and maybe user-made filter presets |
| Before/after compare | Press and hold the preview to see the original |
| Remember the last used filter | The app starts on Gold 200 every launch |
| Settings screen | Frame color, stamp format, default grain |

## Built but not verified

- Light leaks (Warm, Red, Amber) in the editor
- Polaroid frame
- 35mm frame with sprocket holes
- Crop (1:1, 4:3, 3:4) and rotate 90 degrees
- Picking a photo from the gallery and editing it
- The level toggle and its tilt direction

## Known limitations

- Portrait only.
- Rear camera only.
- The emulator camera takes a few seconds to bind. A shutter tap before that shows "Not bound to a valid Camera"; a real phone should be fine.
- The level line's tilt direction is not verified on a real device. If it leans the wrong way, flip the sign in `CameraScreen.kt`.
- The icon is a first draft. Worth redrawing before publishing.
- No photo library screen: saved photos only appear in the phone's gallery app.

## How to build and test

Open the folder in Android Studio, sync, and run on a phone with Android 10 or newer.

Command line on this machine:

```
$env:JAVA_HOME="C:\Users\diogo\android-dev\jdk-17.0.21.1+2"
.\gradlew.bat assembleDebug
```

`run.ps1` builds, boots the `lola` emulator if needed, installs the APK and opens the app.
The Android SDK and JDK live in `C:\Users\diogo\android-dev`, which is outside the repo.
`local.properties` points at that SDK and is git-ignored.

## Code map

| File | What it does |
|---|---|
| `MainActivity.kt` | App root, camera screen vs editor screen, gallery picker |
| `CameraScreen.kt` | CameraX preview, filter chips, grid, level overlay, shutter |
| `EditorScreen.kt` | Preview render, filter, grain, leak, frame, crop and save controls |
| `Filters.kt` | Film filter definitions as color matrices |
| `Processor.kt` | Final render: filter, leak, grain, polaroid and 35mm frames |
| `LevelSensor.kt` | Accelerometer roll angle, only listens while the level is on |
| `Storage.kt` | Save to MediaStore, decode picked photos |
| `Theme.kt` | Dark retro colors (ink, cream, amber) |
| `app/src/main/res/drawable/ic_dalmatian.xml` | App icon |

## Suggested next steps

1. Test the unverified list above on a real phone.
2. Add the date stamp, since it is the most visible Old Roll trait still missing.
3. Add dust and scratches, and the vignette.
4. Draw a polished dalmatian icon.
