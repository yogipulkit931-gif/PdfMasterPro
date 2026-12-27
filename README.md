# PDF Master Pro
Offline-first Android PDF app. Current stage: Phase 1 (foundation).

## Build
- GitHub: push this folder to a repository, open Actions > Build, download the `debug-apk` artifact.
- Local: open in Android Studio (JDK 17, SDK 35, Gradle 8.11.1). The Gradle wrapper is not included.
- Release: `gradle assembleRelease` produces an unsigned APK; add your own signing key.
