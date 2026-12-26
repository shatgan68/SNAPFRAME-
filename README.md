# SNAPFRAME — Android photo booth

SNAPFRAME is an offline Android photo-booth app built with Kotlin and the Android SDK. The Android Studio project is at the repository root; it includes ten bundled design images and does not require an account or network connection for app features.

## Current features

- Ten bundled template images and JPG/PNG template import
- First-pass photo-opening detection with manual add, move, resize, delete, and shape selection
- Full-size capture through the device's camera app (downsampled for editing), plus gallery photo import and per-slot replacement
- Local template saving and reopening
- JPEG composition export to `Pictures/SnapFrame` and Android share-sheet access to the most recent export

The imported image is also used as the artwork overlay during composition. For reliable results, use transparent openings or designs whose openings are visually distinct from their decorations. Detection is a color-region heuristic and its results should be reviewed and corrected in the editor.

## Build

Requirements: JDK 17 and Android SDK Platform 35 with Android Build Tools 35.0.0. The checked-in Gradle wrapper downloads Gradle 8.9 automatically. The first build requires internet access to download Gradle, the Android Gradle Plugin, and SDK dependencies.

Build the debug APK from the repository root:

```sh
./gradlew assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/app-debug.apk`. GitHub Actions runs the same build for pushes and pull requests to `main`; download the `snapframe-debug-apk` artifact from the completed workflow.

Open the repository root in Android Studio and allow Gradle sync to complete. Use JDK 17 and install Android SDK Platform 35 when prompted.

## Known limitations

- Camera capture is delegated to the device's camera app; there is no in-app live preview, timer, or camera-switch control.
- Detection is heuristic rather than AI; imported artwork with decorative elements inside openings may need manual editing.
- Some bundled images are collections of designs and are not automatically split into separate templates.
- The editor does not yet provide pinch-to-zoom photo repositioning, persistent in-progress sessions, PNG export, or template rename/delete controls.
