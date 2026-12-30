# Working on lolacam

Android film camera app. Kotlin, Jetpack Compose, CameraX, Media3 Transformer. Min SDK 29.
One module (`app`), one package (`com.lolacam`), no backend and no network.

[HANDOVER.md](HANDOVER.md) has the code map, how saving works, what has been tested and the known limits.

## Commands

JDK 17 and the Android SDK are needed. `local.properties` (git-ignored) points at the SDK.

| Task | Command |
|---|---|
| Debug build | `./gradlew assembleDebug` |
| Release build | `./gradlew assembleRelease` |
| Build, start the `lola` emulator, install, open | `run.ps1` |

`ZoomBoxTest` covers the zoom gestures; run it with `./gradlew connectedDebugAndroidTest` on a device or emulator (it uninstalls the app afterwards).
Nothing else has automated tests and there is no formatter, so check changes by using the app on an emulator or phone.

## Rules that keep things working

- **One definition of the look.** `Processor.kt` draws it for saved photos and the live preview. `LookShader.kt` repeats the same maths for video, so change both together.
- **`Optics.kt` is one shader for three places.** Its core must stay valid as both GLSL and AGSL, so check photo, video and live preview after a change.
- **The preview canvas has no graphics layer** (`LivePreview.kt`). With one, the blend modes stop mixing with the camera picture.
- **Video export uses `WORKING_COLOR_SPACE_ORIGINAL`** (`VideoProcessor.kt`). Linear light makes clips much darker than the preview.
- **Saving goes through `Darkroom.kt`.** Its scope outlives the screens, so a shot is not lost when the user moves on.
- **Keep the originals.** `Originals.kt` holds the clean photo in `noBackupFilesDir`; editing starts from it.
- **The activity handles rotation itself**, so camera use cases need their `targetRotation` updated.

## Style

- Clear names over comments. Comments explain why, in three lines or fewer.
- Words on screen are short and plain, in sentence case.
- Every screen must work in all three themes (one is light). Use the theme colors (`Ground`, `OnGround`, `Accent`...) for screens, and fixed colors only for marks drawn over a picture.
- Colors come from `Theme.kt`, icons from `Icons.kt`, shared controls from `Ui.kt`.

## Releasing

1. Raise `versionCode` and `versionName` in `app/build.gradle.kts`.
2. Run `./gradlew assembleRelease`. Signing is read from `keystore.properties` at the repo root (git-ignored):

   ```
   storeFile=<path to the .jks file>
   storePassword=...
   keyAlias=lolacam
   keyPassword=...
   ```

3. Install the APK on a device and take a photo and a video.
4. Tag `v<version>` and attach the APK to a GitHub release.

Every release must be signed with the same key, or phones refuse to update the app.
