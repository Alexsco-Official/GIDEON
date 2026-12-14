# GIDEON

**GIDEON** is an Android voice assistant and device companion built with Kotlin. The project combines voice interaction, speech recognition, spoken responses, offline device commands, an online assistant connection, persistent local preferences, and a custom assistant interface.

- **Application ID:** `com.gideon.bridge`
- **Language:** Kotlin
- **Platform:** Android
- **Minimum Android version:** Android 8.0 (API 26)
- **Compile SDK:** 34
- **Target SDK:** 34
- **Current app version:** 1.0 (version code 1)

Repository: [Alexsco-Official/GIDEON](https://github.com/Alexsco-Official/GIDEON)

## Project status

This repository contains the Android application source and Gradle build configuration. This README describes code and configuration present in the repository. It does not imply that every feature has been tested on every Android device or that every optional permission has been granted.

## Features

### Voice assistant
- Background wake-word service and streaming Vosk transcription components.
- Speech capture and text-to-speech response handling.
- Voice interaction service integration for Android assistant entry points.
- Conversation and chat-history components.

### Commands and device actions
- Offline command handling for common actions such as opening supported apps, opening system settings, web and YouTube searches, checking the date and time, reading battery status, adjusting media volume, and controlling the flashlight.
- Structured tool dispatch for supported actions including SMS, calendar events, email composition, clipboard, navigation, location lookup, WhatsApp, contact creation, and file search.
- Android permission handling for actions that require protected device access.

Some actions depend on the relevant app being installed, Android version, device support, and the user granting the required permission. For example, email opens a compatible mail app for composing a message.

### Assistant interface and workspaces
- Main assistant and conversation interfaces.
- Floating assistant overlay and quick-command service.
- Onboarding, settings, command reference, and permission screens.
- Dedicated workspace components for writing, research, teaching, planning, science, coding, and file-related tasks.
- Knowledge and conversation visualisation components.
- A separate launcher activity that can be selected as the Android Home app.

### Android integration
The manifest declares integrations for microphone, camera, contacts, SMS, calendar, location, media and file access, overlays, notifications, Bluetooth, boot events, voice interaction, accessibility, and selected device controls.

These integrations are permission-gated. Users should grant only the access needed for the features they intend to use.

## Technology stack

| Area | Technology |
|---|---|
| Primary language | Kotlin |
| Android build | Android Gradle Plugin 8.0.0 |
| Kotlin plugin | Kotlin 1.8.21 |
| Build system | Gradle 8.0 |
| UI | Android Views, View Binding, Material Components, Jetpack Compose |
| Asynchronous work | Kotlin Coroutines, AndroidX WorkManager |
| Networking | OkHttp |
| Speech recognition | Vosk Android |
| Animation | Lottie |
| JSON serialization | kotlinx.serialization |
| HTTP / assistant communication | OkHttp-based client components |

The Compose compiler extension is configured as 1.4.7. Keep it compatible with the Kotlin version when changing build dependencies.

## Repository layout

```text
GIDEON/
├── app/
│   ├── build.gradle.kts
│   └── src/main/
│       ├── AndroidManifest.xml
│       ├── java/com/gideon/bridge/
│       │   ├── MainActivity*.kt
│       │   ├── Gideon*.kt
│       │   ├── SpeechManager.kt
│       │   ├── VoskStreamingTranscriber.kt
│       │   ├── WakeWordService.kt
│       │   ├── OfflineCommandHandler.kt
│       │   ├── CommandToolHandler.kt
│       │   ├── MemoryManager.kt
│       │   └── workspace and UI components
│       └── res/
├── gradle/
│   └── wrapper/
├── build.gradle.kts
├── gradle.properties
├── gradlew
├── gradlew.bat
├── settings.gradle.kts
└── keystore.properties.template
```

Most application code is under `app/src/main/java/com/gideon/bridge/`. The Android manifest defines the application components, services, receivers, and permissions.

## Requirements

To build the project locally, install:

- Android Studio with Android SDK Platform 34.
- JDK 11 or a compatible JDK supported by the configured Android Gradle Plugin.
- Android SDK Build Tools installed through SDK Manager.
- An Android device or emulator running Android 8.0 (API 26) or later.

The Gradle wrapper is included. Use it rather than installing a separate Gradle version.

## Getting started

### 1. Clone the repository

```bash
git clone https://github.com/Alexsco-Official/GIDEON.git
cd GIDEON
```

### 2. Open the project

Open the repository root in Android Studio and allow Gradle to sync. Install any SDK components Android Studio reports as missing.

### 3. Build the debug APK

On Linux or macOS:

```bash
chmod +x gradlew
./gradlew assembleDebug
```

On Windows:

```bat
gradlew.bat assembleDebug
```

The debug APK is normally generated at:

```text
app/build/outputs/apk/debug/app-debug.apk
```

### 4. Install on a connected device

With USB debugging enabled and Android Platform Tools installed:

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

You can also install the APK through Android Studio.

## Release signing

Release signing reads credentials from a local `keystore.properties` file in the repository root. The repository includes `keystore.properties.template` as a reference.

1. Copy `keystore.properties.template` to `keystore.properties`.
2. Set the path to your release keystore, its store password, key alias, and key password.
3. Keep both `keystore.properties` and the keystore file out of version control.
4. Build the release APK:

```bash
./gradlew assembleRelease
```

The release build is configured to require signing credentials. It will fail if the required properties are missing.

**Signing key security:** Never commit a real keystore or signing password. If a signing password or key was previously exposed, treat it as compromised and assess whether the signing key must be replaced. Moving credentials into a local ignored file prevents future commits but does not remove secrets from earlier Git history.

## Permissions and privacy

GIDEON requests access to sensitive Android capabilities because some assistant actions need to interact with device features. Depending on the features enabled, this may include microphone, location, contacts, SMS, calendar, notifications, accessibility, display-over-other-apps, and broad file access.

- Review each permission request before granting it.
- Accessibility access can expose on-screen content and enable global actions. Enable it only if you intend to use those functions.
- The manifest declares `MANAGE_EXTERNAL_STORAGE`, which grants broad file access on supported Android versions. This is more sensitive than access to selected photos or media.
- Overlay access allows the assistant to display content over other apps.
- Microphone access is needed for voice capture and wake-word operation.
- Some functions require additional system-level settings and may behave differently across manufacturers.

The manifest also sets `usesCleartextTraffic="true"`. Review whether cleartext network traffic is required for your deployment. Prefer HTTPS for network services and avoid sending private information over unencrypted connections.

## Troubleshooting

### Gradle or dependency sync fails
- Confirm that Android SDK Platform 34 is installed.
- Check that Android Studio is using a compatible JDK.
- Run `./gradlew --version` to confirm the Gradle runtime.
- Run `./gradlew assembleDebug --stacktrace` to obtain the full error.
- Keep Kotlin, the Kotlin serialization plugin, and the Compose compiler extension versions aligned with the project configuration.

### Voice recognition does not start
- Confirm microphone permission is granted.
- Check Android battery optimisation and background execution settings for the device.
- Confirm the required Vosk model assets are present in the expected application resources or asset locations.
- Check that the device microphone is available and not being used exclusively by another app.

### A device command does not work
- Confirm the relevant Android permission has been granted.
- Check that the target application is installed.
- Some operations are restricted by Android or the device manufacturer and may not be available to ordinary applications.

### Floating assistant does not appear
- Grant the Android **Display over other apps** permission.
- Confirm that the overlay service is allowed to run in the background.
- Check notification and foreground-service restrictions on the device.

## Development notes

- Keep signing credentials out of source control.
- Do not remove or rename manifest services and receivers without checking their references in the Kotlin source.
- Test permission-dependent functions on a real device as well as an emulator.
- When changing Kotlin versions, review the serialization plugin and Compose compiler compatibility together.
- Treat the Android manifest as a security-sensitive part of the application.

## Contributing

Changes should preserve existing application behaviour and should be tested before being merged.

1. Fork the repository.
2. Create a focused branch for your change.
3. Make and test the change.
4. Submit a pull request with a clear description of the change and its test results.

## Author

**Alexsco**  
GitHub: [@Alexsco-Official](https://github.com/Alexsco-Official)

## License

No license file was present in the repository when this README was prepared. Unless a license is added, the project remains subject to the default copyright rules. Do not assume that others have permission to redistribute or modify it.
