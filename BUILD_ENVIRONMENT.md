# Qure Android build environment

Qure targets Android API 35, uses Android Gradle Plugin 8.7.3, and pins Gradle 8.9. Use JDK 17 (JDK 21 also works with this Gradle release).

## Linux / macOS

1. Install JDK 17+, `curl`, and `unzip`.
2. Optional: set `ANDROID_SDK_ROOT` to a custom SDK directory. The default is `~/Android/Sdk`.
3. Run `./scripts/install-android-sdk.sh`. This downloads Google's official Android Command-line Tools (version 15859902), verifies the published SHA-256 checksum, then installs `platform-tools`, `platforms;android-35`, and `build-tools;35.0.0`.
4. For each new terminal, load the environment with `source ./scripts/android-sdk-env.sh`. This exports `ANDROID_SDK_ROOT`, `ANDROID_HOME`, and adds SDK tools to `PATH` for that shell.
5. Run `./gradlew assembleDebug`.

## Windows PowerShell

1. Install JDK 17+.
2. Run `Set-ExecutionPolicy -Scope Process Bypass` if your PowerShell policy blocks local scripts.
3. Run `./scripts/install-android-sdk.ps1`. It downloads Google's official Windows Command-line Tools, verifies SHA-256, installs API 35/platform-tools/build-tools 35.0.0, and saves `ANDROID_SDK_ROOT`, `ANDROID_HOME`, and SDK tool paths to the current user's environment. Open a new terminal after installation.
4. Run `./gradlew.bat assembleDebug`.

The SDK binaries are downloaded from Google during setup and are not embedded in this source ZIP. Google SDK license terms must be accepted before use. A network connection is required for initial setup.
