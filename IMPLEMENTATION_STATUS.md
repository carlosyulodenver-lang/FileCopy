# Undo Explorer — implementation and verification status

This archive is a **starter implementation**, not the complete application described in the requested specification. Do not treat the presence of an Undo button or Shizuku permission prompt as proof that the requested capabilities exist.

## Implemented in the uploaded source

- Kotlin Android application, minSdk 26, Gradle Kotlin DSL.
- SAF document-tree selection with persisted URI permission.
- Basic single-folder browsing and single-item selection.
- Recursive SAF copy for files and directories.
- Move implemented as copy-then-delete.
- One persisted SharedPreferences undo record for the latest copy/move.
- Undo copy removes the copied item; undo move copies it back and removes the destination copy, refusing if the original name is occupied.
- Shizuku API/provider dependencies and permission request/status display.
- A GitHub Actions workflow that attempts `assembleDebug` and uploads the APK.

## Required capabilities that are NOT implemented

- Shizuku UserService, binder interface, service lifecycle, or any privileged filesystem operation. Shizuku is only detected and permission-requested.
- Room database, durable multi-entry operation journal, transaction state machine, crash recovery, or per-operation undo history.
- Undo delete, rename, create, replace, and metadata restoration.
- Multi-select, recent files, settings, Material 3 components, theme switching, breadcrumbs, and search.
- Background worker/coroutine operations, progress reporting, cancellation, and robust partial-operation recovery.
- Replace/Skip/Keep Both/Cancel conflict workflow. Existing destination names are simply rejected.
- Explicit SD-card discovery and broad storage browsing; access is limited to folders granted through SAF.
- Change detection/fingerprints before undo. The current implementation can therefore act on items changed since the original operation.
- Automated unit/instrumentation tests for filesystem and undo behavior.

## Verification performed in this environment

A local build was attempted with `gradle assembleDebug`, but this environment has no `gradle` executable, no configured `ANDROID_HOME`, and no installed Android SDK detected. The archive also contains no Gradle wrapper (`gradlew`). Consequently, compilation and APK generation could not be verified here. The GitHub Actions workflow has not been run, so no APK artifact is claimed.

## Important correctness limitations

- The undo record is overwritten by each new operation, so only the most recent copy/move is retained.
- The record is written after the filesystem operation; a process/device crash in between can leave an unjournaled mutation.
- Move is not atomic: it copies then deletes. Provider errors or process death can leave both copies or partial state.
- Recursive cleanup is best-effort and provider-dependent.
- SAF providers differ in their support for rename, delete, create, metadata, and directory traversal.
- The current code does not implement the requested safe-undo validation against external modifications.

## Recommended next implementation milestones

1. Add a real Shizuku UserService and route only explicitly supported operations through it, retaining SAF for user-granted document providers.
2. Add Room entities for operation, item, and transaction state; persist intent before mutation and update state as each item completes.
3. Implement per-item manifests and recovery/rollback for partial copy/move/delete/replace/rename/create operations.
4. Add content/metadata fingerprints and destination collision confirmation before undo.
5. Add tests using temporary filesystem fixtures for nested trees, partial failures, collisions, process restart, and reverse-order undo.
6. Implement Material 3 navigation, multi-select, search, recents, and operation progress UI.
7. Run CI on GitHub with Android SDK setup and retain the resulting APK artifact.
