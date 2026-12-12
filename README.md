# FRIDAY-AI

FRIDAY is being developed as a personal Android assistant. The current Android starter provides typed or spoken questions, spoken answers from Anthropic Claude, and a phone battery readout. The Anthropic API key is encrypted with Android Keystore and stored only on the device.

## Run the Android app

1. Open this repository in Android Studio (Android SDK 35 and JDK 17 are required).
2. Let Android Studio sync the Gradle project and install the app on an Android 8.0+ device or emulator.
3. Launch FRIDAY, enter your Anthropic API key, and tap **Save API key**.
4. Ask a question by typing and tapping **Send**, or grant microphone permission and tap **Speak**. FRIDAY reads answers aloud when text-to-speech is available.

The API key is sent to Anthropic to answer questions. Do not share it. Speech recognition uses the Android device's configured recognition service and may send audio to that service; review its privacy settings. Conversation history remains in app memory and is not saved between launches.

## Planned, permissioned integrations

- Gmail and Google Calendar through Google's sign-in and OAuth consent flows; actions should be reviewed before they are applied.
- Explicitly consented, on-device camera enrollment and recognition.
- User-approved app launching and task actions using supported Android APIs.
- A foreground-service wake phrase only after a clear microphone notification and Android permission/setup.
- Security checks that report observable signals without claiming to prove a phone is or is not hacked.

Android apps run in a security sandbox. FRIDAY cannot silently control every app or inspect the whole operating system, and no ordinary app can reliably detect every compromise. Those capabilities require separate integrations, user-granted permissions, and careful device-specific testing; they are not included in this starter.
