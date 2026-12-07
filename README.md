# SafeKeys

SafeKeys is an Android app that helps protect people from harmful messages in their everyday chats. It works on the device, has no internet permission, and does not store or send the text of the messages it reads.

The app is written in Kotlin with Jetpack Compose and Room. The user interface is mostly in Hebrew, with English support for the dictionary and detection tests.

## Features

- **Safe keyboard (Input Method Editor).** `SafeKeysIme` is a keyboard service that checks text as it is typed. Hebrew and English layouts are defined in `keyboard/KeyboardLayouts.kt`.
- **Incoming message monitoring.** `NotificationMonitorService` is a notification listener. It analyses incoming messages from the chat apps the user chooses (see `notifications/MonitoredApps.kt`) and raises alerts through `AlertNotifier`.
- **On-screen chat monitoring.** `ChatScreenMonitorService` is an accessibility service. It reads the open conversation only in supported messaging apps, and shows a small overlay (`ChatOverlay`) above the chat when it detects a problem. Password fields, the text input field, and other apps (such as banking) are not read.
- **Detection pipeline.** The `detection` package contains a rule-based classifier (`RuleClassifier`), text normalisation for Hebrew and English (`TextNormalizer`), severity and category models (`Detection.kt`), and guidance texts (`DangerGuide`, `IncomingAdvice`, `SoftenSuggestions`).
- **Alerts and help.** `AlertActivity` and `DangerActivity` show alerts, including full-screen urgent help when the phone is locked. `HelpActions` and `BlockReportGuide` offer next steps such as blocking or reporting a sender.
- **Incognito mode.** A Quick Settings tile (`IncognitoTileService`) pauses monitoring for a while.
- **Muted conversations.** Conversations can be muted; they are stored in hashed form (`MutedConversations`).
- **Local storage only.** Settings, hashed muted conversations, and anonymous daily counts are stored in a local Room database (`data/SafeKeysDatabase.kt`).

## Privacy and permissions

- The app does **not** request the `INTERNET` permission, so data cannot leave the device.
- Message text is analysed on the device and is not persisted.
- Each sensitive permission is enabled by the user from a system setting:
  - Keyboard service: *Settings > Keyboards > enable SafeKeys*.
  - Notification access: *Settings > Notifications > Notification access > SafeKeys*.
  - Accessibility service: *Settings > Accessibility > Installed apps > SafeKeys*.
  - Notifications (Android 13+): requested on the setup screen.
  - Full-screen intent (Android 14+): can be toggled in *Settings > Apps > SafeKeys*.
- On Android 13 and later, a sideloaded app may need "Allow restricted settings" before notification access and accessibility can be enabled.

## Project structure

```
SafeKeys/
├── app/
│   ├── build.gradle.kts              # Module configuration and dependencies
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml
│       │   ├── assets/               # dictionary_he_en.txt (Hebrew/English word list)
│       │   ├── java/app/safekeys/
│       │   │   ├── MainActivity.kt   # Setup checklist and entry screen
│       │   │   ├── SafeKeysApp.kt    # Application class (initialises AppState)
│       │   │   ├── accessibility/    # On-screen chat reading and overlay
│       │   │   ├── alerts/           # Alert and danger screens, help actions
│       │   │   ├── data/             # Room entities, database, rules, app state
│       │   │   ├── detection/        # Classifier, normaliser, guidance texts
│       │   │   ├── incognito/        # Quick Settings tile and stop receiver
│       │   │   ├── keyboard/         # Input method service and layouts
│       │   │   ├── notifications/    # Notification listener, alerts, muting
│       │   │   └── settings/         # Consent, settings, incognito card
│       │   └── res/                  # Strings, colours, themes, drawables, icons
│       └── test/                     # JVM unit tests
├── gradle/wrapper/                   # Gradle wrapper
├── build.gradle.kts
├── settings.gradle.kts
├── gradle.properties
├── gradlew / gradlew.bat
└── .gitignore
```

## Requirements

- Android Studio (recent stable version) or the Android SDK command-line tools
- JDK 17
- Android SDK with platform **35** installed
- Android device or emulator running **Android 8.0 (API 26)** or later

## Getting started

1. Clone the repository:

   ```bash
   git clone https://github.com/shirel1233/SafeKeys.git
   cd SafeKeys
   ```

2. Create a `local.properties` file in the project root that points to your SDK. Android Studio creates this file automatically. The file is git-ignored and must not be committed:

   ```properties
   sdk.dir=C\:\\Users\\<you>\\AppData\\Local\\Android\\Sdk
   ```

3. Open the `SafeKeys` folder in Android Studio and let Gradle sync, or build from the command line:

   ```bash
   ./gradlew assembleDebug
   ```

   On Windows, use `gradlew.bat assembleDebug`.

4. Install the debug build on a device, then open SafeKeys and follow the setup checklist to enable the keyboard, notification access, and accessibility service.

## Testing

Unit tests live in `app/src/test/java/app/safekeys/` and cover the detection rules, text normalisation, monitoring rules, the alert policy, and chat-screen parsing.

```bash
./gradlew test
```

To run the tests of the debug variant only:

```bash
./gradlew testDebugUnitTest
```

## Configuration notes

- The application ID is `app.safekeys`, `minSdk` is 26, `targetSdk` and `compileSdk` are 35.
- The current version is `0.5.0` (`versionCode` 5), set in `app/build.gradle.kts`.
- Lint is configured to skip the `GradleDependency` check until SDK 36 is installed.
- Release builds currently have minification disabled (`isMinifyEnabled = false`).

## Limitations

- Detection is rule-based and will not catch every harmful message. It is a safety aid, not a replacement for talking with a trusted adult or contacting the relevant authorities.
- Reading on-screen content depends on each messaging app's accessibility tree and may change with app updates.
- Some Android vendors restrict notification and accessibility access for sideloaded apps.

## Contributing

1. Fork the repository and create a feature branch.
2. Keep changes covered by unit tests where possible.
3. Run `./gradlew test` before opening a pull request.
4. Never add code that sends message content off the device or adds the `INTERNET` permission without a documented, reviewed reason.

## License

No license has been chosen yet. Until one is added, all rights are reserved by the author.
