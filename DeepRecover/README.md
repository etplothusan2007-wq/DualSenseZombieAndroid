# DeepRecover for Android

DeepRecover is a privacy-conscious Android video inventory and file-checking app.

## Features
- Select a folder or SD-card directory using Android's Storage Access Framework.
- Recursively list accessible video files.
- Identify common container signatures (MP4/MOV, Matroska/WebM, RIFF/AVI and MPEG).
- Show file sizes and basic header-read status.
- Export a copy of a selected file to a location chosen by the user.
- No broad storage permission and no network permission.

## Build
Open this `DeepRecover` folder as an Android Gradle project in Android Studio, or run:

```bash
gradle assembleDebug
```

The APK is created at `app/build/outputs/apk/debug/app-debug.apk`.

## Important recovery limits
This app scans files that Android exposes through a folder permission. It does not recover deleted sectors, bypass Android encryption, or restore data after a factory reset. On modern encrypted Android devices, a factory reset normally destroys the keys needed to decrypt old internal-storage data. A recognised header is only a quick signature check, not proof that a video is complete or playable.

## Privacy
The app has no internet permission. Scanning and exporting happen locally on the device.
