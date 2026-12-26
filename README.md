# SNAPFRAME 1.1 — Android source project

SNAPFRAME is an offline Android photo-booth editor. This package contains the Android source project and ten bundled template images. It is a **buildable-source handoff**, not a precompiled APK.

## Included features

- Ten bundled template designs and custom JPG/PNG template import
- Automatic first-pass photo-opening detection
- Manual photo-opening add, move, resize, delete, and shape selection (rectangle, rounded, oval, heart)
- Capture a photo using the device camera app and import/replace a slot from the gallery
- Save and reopen custom templates on the device
- Compose and export the finished design to `Pictures/SnapFrame`

## Build requirements

- Android Studio with JDK 17
- Android SDK Platform 35 and a compatible Android build-tools installation
- Internet access on the first build so Gradle can download the Android Gradle Plugin and Kotlin plugin

Project versions: Android Gradle Plugin 8.7.3, Kotlin 2.0.21, compile SDK 35, min SDK 23, target SDK 35.

## Build an APK in Android Studio

1. Extract this ZIP to a normal folder.
2. In Android Studio choose **Open** and select the `SnapFrame-Android` folder (the folder containing `settings.gradle.kts`).
3. Allow Gradle sync to finish. If prompted, install Android SDK Platform 35 and use JDK 17.
4. Choose **Build → Build Bundle(s) / APK(s) → Build APK(s)**.
5. The debug APK is normally written to `app/build/outputs/apk/debug/app-debug.apk`.

## AIDE compatibility

This project uses Kotlin and Kotlin DSL Gradle files with Android Gradle Plugin 8.7.3. Older AIDE releases may not support this toolchain. AIDE's file browser showing the folder does not mean the project has synced or built. Do not rename Gradle files or change plugin versions at random. If AIDE cannot sync this project, use a compatible Android Studio build environment.

## Current limitations

- The camera action uses Android's basic `TakePicturePreview` contract, which may return a small preview image rather than a full-resolution capture.
- Automatic detection is a color-region heuristic, not AI; review and correct detected spaces manually.
- The current bundled collection-sheet images are included as designs, but are not automatically divided into individual template files.
- The overlay approach can clear artwork that overlaps a photo opening.
- This environment does not contain the Android SDK/Gradle toolchain, so an APK could not be compiled or device-tested here. Treat the APK build as pending until a successful build is completed in Android Studio.
