# Publish this package to GitHub

This archive is arranged with the Android project at the repository root. For the repository `richestatez/QureMain`:

1. Extract this ZIP.
2. Open https://github.com/richestatez/QureMain.
3. Choose **Add file → Upload files**.
4. Upload the *contents* of the extracted `Qure-GitHub-Ready` folder (not the enclosing folder) so that `app/`, `build.gradle.kts`, `settings.gradle.kts`, and `.github/` appear at the repository root.
5. Commit to `main`.
6. Open **Actions** and run **Qure Android APK** (or push a change under `app/`). The debug APK will be available as the `Qure-debug-apk` workflow artifact.

## Build configuration

- Android application ID: `com.amdroid.qure`
- Compile SDK / Target SDK: 35
- Java target: 17
- Gradle: 8.9
- CI builds with the installed Gradle distribution. The source archive contains the Gradle wrapper script and properties but not `gradle-wrapper.jar`.

## Secrets and credentials

`app/google-services.json` is intentionally ignored by Git. Add the Firebase Android configuration locally or through an appropriately secured CI secret workflow if Firebase is required. Never commit service-account JSON, signing keys, passwords, or private tokens.
