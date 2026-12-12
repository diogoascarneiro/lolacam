$tools = "C:\Users\diogo\android-dev"
$env:JAVA_HOME = "$tools\jdk-17.0.21.1+2"
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
$adb = "$tools\sdk\platform-tools\adb.exe"

& "$tools\gradle-8.9\bin\gradle.bat" assembleDebug --console=plain -q
if ($LASTEXITCODE -ne 0) { exit 1 }

if (-not (& $adb devices | Select-String "emulator|device$")) {
    Start-Process "$tools\sdk\emulator\emulator.exe" -ArgumentList "-avd", "lola", "-camera-back", "virtualscene" -WindowStyle Hidden
    & $adb wait-for-device
}
& $adb install -r app\build\outputs\apk\debug\app-debug.apk
& $adb shell pm grant com.lolacam android.permission.CAMERA
& $adb shell am start -n com.lolacam/.MainActivity
