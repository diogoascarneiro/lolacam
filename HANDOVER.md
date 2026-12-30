# Handover

lolacam is an Android camera app for shooting photos and video with old film looks, inspired by Old Roll.
It is a personal project, free and with no ads.

Stack: Kotlin, Jetpack Compose, CameraX, Media3 Transformer (video export), min SDK 29 (Android 10).

## Status

Tested on the `lola` emulator (Android 15) on 30 Dec 2026. **Nothing has been tried on a real phone yet.**

| Area | Status on the emulator |
|---|---|
| Live preview with filter, grain, vignette, dust, leak, Polaroid frame | Works |
| Photo capture, editor, save to `Pictures/lolacam` | Works |
| Editor: 35mm frame, crop 1:1, rotate, date stamp | Works |
| Gallery import | Works |
| Remember last filter, press-and-hold compare (camera) | Works |
| Saved looks (save from camera, listed in Settings) | Works. Applying and deleting a look not tried |
| Settings screen | Opens and shows values. Changing each setting not tried |
| Front camera and level line | Work with the emulated camera and sensor |
| Video, rear and front | Works: 3:4, look baked in, audio track present (emulator audio was off, so the sound itself is unheard) |
| Front camera photo, compare in the editor, SHUFFLE dust | Not tried |

The new film stocks and effect strengths are still guesses that need tuning by eye on a real screen.

## How video works

CameraX records the raw clip. Media3 Transformer then re-encodes it (H.264) with:

1. the film filter as one 4x4 color matrix (`FilmFilter.matrix4x4ColumnMajor`), then
2. one overlay holding leak, vignette, dust, frame and grain. Grain cycles through 4 pre-rendered frames at about 12 fps.

The result is saved to `Movies/lolacam`. The date stamp is not applied to video.
Media3 works in linear light by default, which made clips much darker than the preview. `VideoProcessor.kt` sets `WORKING_COLOR_SPACE_ORIGINAL`; keep it.
The recorder is set to 4:3 so clips match the preview's shape.

## Known limitations

- Portrait only.
- The level line's tilt direction is not verified on a real device. If it leans the wrong way, flip the sign in `CameraScreen.kt`.
- The icon is a raster image at one size (432px). It has no themed (monochrome) version.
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
The `lola` emulator works on this PC (virtualization and Windows Hypervisor Platform are on). Agents run it with `-no-window` and read the screen with `adb exec-out screencap`.
For a real phone, use `adb install -r app\build\outputs\apk\debug\app-debug.apk`.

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
| `app/src/main/res/mipmap-xxxhdpi/ic_launcher_foreground.png` | App icon: Lola in an instant photo, on `lola_icon_background` |

## Suggested next steps

1. Try it on a real phone, especially video, audio and the level tilt direction.
2. Tune the new film stocks and effect strengths by eye.
3. Add a photo library screen and a progress bar for video export.
