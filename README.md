# Qure Android Security — deployment source

Single-module Android application (`:app`) using application ID `com.amdroid.qure`.
The project is configured with **compileSdk 35** and **targetSdk 35**.

## Install Android Command-line Tools and Android SDK 35
The setup scripts download Google's official Android Command-line Tools, verify the package checksum, install SDK Platform 35, Build Tools 35.0.0, and Platform Tools, and configure `ANDROID_SDK_ROOT`.

**Linux / macOS** (JDK 17+, `curl`, and `unzip` required):
```bash
./scripts/install-android-sdk.sh
source ./scripts/android-sdk-env.sh
```

**Windows PowerShell** (JDK 17+ required):
```powershell
./scripts/install-android-sdk.ps1
```
The Windows installer saves `ANDROID_SDK_ROOT`, `ANDROID_HOME`, and SDK tool paths to the current user's environment. Open a new terminal after setup.

Default SDK locations are `~/Android/Sdk` on Linux/macOS and `%LOCALAPPDATA%\Android\Sdk` on Windows. Set `ANDROID_SDK_ROOT` before running the installer to choose another location. The SDK binaries are downloaded during setup and are not embedded in this source ZIP; accept Google's SDK licenses when prompted.

## Build
Use JDK 17 and a compatible Gradle installation. Run `./gradlew assembleDebug` if the Gradle
wrapper is available, otherwise run `gradle assembleDebug`.
APK output: `app/build/outputs/apk/debug/app-debug.apk`.

## Included
- User-approved Android `VpnService` destination-range filtering (IPv4 CIDRs only).
- Do Not Disturb control after the user grants Notification Policy Access.
- Optional Android Device Administrator request for the explicitly described screen-lock feature.
- Encrypted app-private audit history and device metadata logging.
- Optional Firebase/Google sign-in when the owner supplies matching `google-services.json`.

## Android platform limits
This project does not bypass scoped storage, Android permissions, or device-owner provisioning.
An ordinary app cannot silently disable mobile data, disable all radios, terminate every external
connection, or block traffic outside its VPN interface. The VPN drops only IPv4 CIDR ranges
entered by the user; all other traffic remains on Android's normal network path. This is not a
full-device kill switch. DND requires explicit Notification Policy Access. Device Owner privileges
require managed-device provisioning and are not self-granted. Emergency calling and Android
system behavior remain controlled by Android.

## Firebase
If desired, place the owner's `google-services.json` inside `app/`. It must target
`com.amdroid.qure`. Do not commit private signing keys or service-account credentials.

## Recovery
VPN access can be revoked in Android settings; use Stop VPN Filtering in the app.
DND can be restored from the app or Android settings. The app reports permission requirements
rather than claiming a control is active before Android accepts it.
