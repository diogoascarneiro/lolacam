# Handover

lolacam is an Android camera app for shooting photos and video with old film looks, inspired by Old Roll.
It is a personal project, free and with no ads.

Stack: Kotlin, Jetpack Compose, CameraX, Media3 Transformer (video export), min SDK 29 (Android 10).

## Status

All the features from the old "planned" list are now written and the app **compiles** (`assembleDebug` passes).
**None of the new code has been run on a device or emulator.** The dev PC had no hardware virtualization when this was written, so everything below marked "new" needs a first test on a real phone.

| Area | Status |
|---|---|
| Rear camera with live film filter | Worked before this round |
| Rule-of-thirds grid, tilt level | Worked / level toggle never tested on a device |
| Editor: filter intensity, grain, leak, Polaroid and 35mm frames, crop, rotate, gallery import | Built earlier, never verified |
| Save to `Pictures/lolacam` | Worked before this round |
| Remember last filter (and grid setting) | New, untested |
| 16 film stocks (added Ektar, Velvia, Kodachrome, 800T, Lomo, Cross, Instant, Sepia, Tri-X, HP5) | New, untested; the numbers are guesses and need tuning by eye |
| Vignette: toggle on camera, slider in editor | New, untested |
| Dust and scratches: toggle on camera, slider + shuffle in editor | New, untested |
| Grain on the live preview (animated) | New, untested |
| Light leaks and frames on the live preview | New, untested. The preview uses normal blending, the saved photo uses Screen, so they look slightly different |
| Front camera (FLIP button, only shown when the phone has one) | New, untested; photos are mirrored in code to match the preview |
| Video (PHOTO/VIDEO switch beside the shutter) | New, untested. See "How video works" |
| More stocks and user presets | Stocks added. "SAVE LOOK" on the camera and in the editor saves filter, strength, grain, vignette, dust, leak and frame as a named look. Delete looks in Settings |
| Before/after compare | Press and hold the camera preview or the editor image |
| Settings screen | New, untested: default grain and vignette, stamp default and format, Polaroid color, saved looks |
| Date stamp | New, untested. Off by default (the owner does not care about it), toggle with STAMP on the camera or the Stamp tab in the editor. Photos only |

## How video works

CameraX records the raw clip. Media3 Transformer then re-encodes it (H.264) with:

1. the film filter as one 4x4 color matrix (`FilmFilter.matrix4x4ColumnMajor`), then
2. one overlay holding leak, vignette, dust, frame and grain. Grain cycles through 4 pre-rendered frames at about 12 fps.

The result is saved to `Movies/lolacam`. The date stamp is not applied to video.
Things to check first on a device: the overlay covers the whole frame, the colors match the preview, audio is kept, and a clip shot on the front camera is not flipped.
If `OverlayEffect` misplaces the overlay, set `OverlaySettings` scale in `VideoProcessor.kt` so it matches the frame size.

## Known limitations

- Portrait only.
- The level line's tilt direction is not verified on a real device. If it leans the wrong way, flip the sign in `CameraScreen.kt`.
- The icon is a first draft. Worth redrawing before publishing.
- No photo library screen: saved photos only appear in the phone's gallery app.
- Video is processed after recording, so a long clip means a wait. There is no progress bar.
- Live preview effects are an approximation of the saved result (blend modes differ).
- The emulator camera takes a few seconds to bind. A shutter tap before that shows "Not bound to a valid Camera".

## How to build and test

Open the folder in Android Studio, sync, and run on a phone with Android 10 or newer.

Command line on this machine:

```
$env:JAVA_HOME="C:\Users\diogo\android-dev\jdk-17.0.21.1+2"
.\gradlew.bat assembleDebug
```

`run.ps1` builds, boots the `lola` emulator if needed, installs the APK and opens the app.
The JDK and Android SDK live in `C:\Users\diogo\android-dev`, outside the repo. `local.properties` points at that SDK and is git-ignored (`sdk.dir=C:/Users/diogo/android-dev/sdk`).
The `lola` emulator image is installed, but the emulator needs hardware virtualization (BIOS setting plus the Windows Hypervisor Platform feature). Until that is on, test on a USB phone with `adb install -r app\build\outputs\apk\debug\app-debug.apk`.

## Code map

| File | What it does |
|---|---|
| `MainActivity.kt` | App root: camera, editor and settings screens, gallery picker |
| `CameraScreen.kt` | CameraX preview, filter and look chips, effect toggles, live overlays, compare, front camera, photo and video capture |
| `EditorScreen.kt` | Preview render and the tabbed edit controls, compare, save |
| `SettingsScreen.kt` | Defaults and saved looks |
| `AppSettings.kt` | SharedPreferences settings and `LookPreset` |
| `Filters.kt` | Film stocks as color matrices, plus the 4x4 form used for video |
| `Processor.kt` | Final photo render, and `renderOverlay` for the live preview and video |
| `VideoProcessor.kt` | Media3 export of a recorded clip with the look baked in |
| `LevelSensor.kt` | Accelerometer roll angle, only listens while the level is on |
| `Storage.kt` | Save photos and videos to MediaStore, decode picked photos, read EXIF date |
| `Ui.kt` | Shared chips, slider, name dialog |
| `Theme.kt` | Dark retro colors (ink, cream, amber) |
| `app/src/main/res/drawable/ic_dalmatian.xml` | App icon |

## Suggested next steps

1. Run on a phone and go through every "untested" row above.
2. Tune the new film stocks and effect strengths by eye.
3. Draw a polished dalmatian icon.
4. Add a photo library screen and a progress bar for video export.
