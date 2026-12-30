# Handover

lolacam is an Android camera app for shooting photos and video with old film looks, inspired by Old Roll.
It is a personal project, free and with no ads.

Stack: Kotlin, Jetpack Compose, CameraX, Media3 Transformer (video export), min SDK 29 (Android 10).

## Status

Tested on the `lola` emulator (Android 15) on 30 Dec 2026. **Nothing has been tried on a real phone yet.**

| Area | Status on the emulator |
|---|---|
| Live preview: filter, grain, vignette, dust, leak, frames | Works, and matches the saved photo and video |
| Photo capture, editor, save to `Pictures/lolacam` | Works |
| Editor: 35mm frame, crop 1:1, rotate, date stamp | Works |
| Video, rear and front | Works: look baked in, progress bar, audio track present (emulator audio was off, so the sound itself is unheard) |
| Library: grid, play video, edit photo, delete, import from the gallery | Works |
| Library: share | Not tried |
| Landscape: camera, editor, library, settings, rotating while open | Works |
| Level line in portrait and landscape | Works with the emulated sensor |
| Remember last filter, keep toggles between shots, press-and-hold compare (camera) | Works |
| Saved looks (save from camera, listed in Settings) | Works. Applying and deleting a look not tried |
| Settings screen | Opens and shows values. Changing each setting not tried |
| Front camera photo, compare in the editor, SHUFFLE dust | Not tried |

The new film stocks and effect strengths are still guesses that need tuning by eye on a real screen.

## How the look is drawn

`Processor.kt` is the single definition: color matrix, leak (Screen), vignette and dust, grain (Overlay), date stamp, frame.

- **Saved photo:** `Processor.render` draws those in order onto the bitmap.
- **Live preview:** `LivePreview.kt` draws the same layers with the same blend modes over the camera view. The canvas must not get its own graphics layer, or the blend modes stop mixing with the camera pixels.
- **Video:** CameraX records a raw 4:3 clip, then Media3 Transformer re-encodes it (H.264) through one GL shader in `LookShader.kt`, which repeats the same math. The date stamp is photo-only.

Change an effect in `Processor.kt` and check whether `LookShader.kt` needs the same change.
Media3 works in linear light by default, which made clips much darker than the preview. `VideoProcessor.kt` sets `WORKING_COLOR_SPACE_ORIGINAL`; keep it.

## Known limitations

- The level line's tilt direction is not verified on a real device. If it leans the wrong way, flip the sign in `CameraScreen.kt`.
- The icon is a raster image at one size (432px). It has no themed (monochrome) version.
- The library only lists files lolacam saved itself. After a reinstall, older shots show up only in the phone's gallery app.
- Video is processed after recording, so a long clip means a wait.
- The activity handles rotation itself. Other system changes (such as font size) still restart it and drop an open edit.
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
| `MainActivity.kt` | App root: camera, editor, library and settings screens, gallery picker |
| `CameraScreen.kt` | CameraX setup, filter and look chips, effect toggles, compare, photo and video capture |
| `CameraState.kt` | The camera's choices, kept while other screens are open |
| `LivePreview.kt` | The camera view with the look layered on top |
| `EditorScreen.kt` | Preview render and the tabbed edit controls, compare, save |
| `LibraryScreen.kt` | Saved photos and videos: grid, player, edit, share, delete, import |
| `SettingsScreen.kt` | Defaults and saved looks |
| `AppSettings.kt` | SharedPreferences settings and `LookPreset` |
| `Filters.kt` | Film stocks as color matrices, plus the 4x4 form used for video |
| `Processor.kt` | The look: final photo render and the layers the preview and video use |
| `VideoProcessor.kt` | Media3 export of a recorded clip, with progress |
| `LookShader.kt` | GL version of the look for video |
| `Rotation.kt` | Display rotation and orientation helpers |
| `LevelSensor.kt` | Accelerometer roll angle, only listens while the level is on |
| `Storage.kt` | Save, list and delete in MediaStore, decode picked photos, read EXIF date |
| `Ui.kt` | Shared chips, slider, top bar, name dialog |
| `Theme.kt` | Dark retro colors (ink, cream, amber) |
| `app/src/main/res/mipmap-xxxhdpi/ic_launcher_foreground.png` | App icon: Lola in an instant photo, on `lola_icon_background` |

## Suggested next steps

1. Try it on a real phone, especially video, audio and the level tilt direction.
2. Tune the new film stocks and effect strengths by eye.
