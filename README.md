# Undo Explorer

A small Android file manager starter project focused on undoing copy and move operations.

## What it does

- Choose a folder with Android's Storage Access Framework (SAF).
- Browse folders and files.
- Select one item, then choose Copy or Move.
- Open a destination folder and tap **Paste here**.
- Undo the latest copy (removes the copy) or move (copies the item back to its original parent, then removes the moved copy).
- Create folders.
- Persist the last undo record across app restarts.
- Detect/request Shizuku permission and show connection status.

## Important scope notes

This is a deliberately small first version:
- Operations are SAF-based. The user must choose a folder and grant access. Shizuku permission status is integrated, but this version does **not** route file operations through a Shizuku UserService or bypass Android's storage restrictions.
- Only the most recent copy/move is undoable. A multi-entry journal, redo, delete/rename undo, and replace/overwrite undo are not implemented yet.
- Copy/move currently operates on one selected item at a time.
- Replace is intentionally refused when a destination name already exists. This protects the existing file and keeps undo reliable.
- Android document providers differ. Some removable-storage providers may not support every operation.
- For a move, the app copies first and deletes the source only after the copy succeeds. Undo move restores the original before deleting the moved copy.
- If the original location is occupied when undoing a move, the app stops rather than overwriting anything.

## Build an APK on GitHub

1. Create a new GitHub repository.
2. Upload the contents of this ZIP to the repository root.
3. Open **Actions** and run **Build Android APK** (or push to `main`).
4. Open the completed workflow run.
5. Download the `UndoExplorer-debug-apk` artifact and extract the APK.

The workflow uses Gradle on GitHub Actions and runs `gradle assembleDebug`. See the official [Gradle GitHub Actions guide](https://docs.gradle.org/current/userguide/github-actions.html).

## Build locally

Open the folder in Android Studio with Android SDK Platform 35 installed and JDK 17 configured. If you use a local Gradle installation, run:

```bash
gradle assembleDebug
```

The APK is generated at:

```text
app/build/outputs/apk/debug/app-debug.apk
```

Android's official command-line build guide documents `assembleDebug` and the APK output directory:
https://developer.android.com/build/building-cmdline

## Shizuku setup

1. Install and start Shizuku.
2. Open Undo Explorer.
3. Tap **Shizuku** and grant permission when prompted.

Shizuku API integration follows the official RikkaApps API guide:
https://github.com/RikkaApps/Shizuku-API

Shizuku ADB privileges vary by Android version and are not equivalent to root. The app must not assume that granting Shizuku permission means every protected path is accessible.

## Project structure

```text
UndoExplorer/
  app/
    build.gradle.kts
    src/main/
      AndroidManifest.xml
      java/app/undoexplorer/MainActivity.kt
  .github/workflows/build-apk.yml
  build.gradle.kts
  settings.gradle.kts
  gradle.properties
```
