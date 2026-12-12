# FRIDAY-AI

FRIDAY is a personal Android assistant. It listens for **“Hey Friday”** after microphone permission is granted, then accepts spoken questions and reads Claude's answers aloud. The app shows the phone's battery level and has an animated holographic HUD. Chat typing has been removed.

Say **“Hey Friday, change the HUD to blue”** to switch the HUD color by voice. Orange, blue, cyan, purple, pink, green, red, and white themes are available, with matching aliases such as amber, teal, violet, and lime. Theme commands are handled locally and saved on the device; they are not sent to Claude.

## Run the Android app

1. Open this repository in Android Studio (Android SDK 35 and JDK 17 are required).
2. Install on Android 12 or newer with an available **on-device** speech-recognition service.
3. Launch FRIDAY and grant microphone access. Listening starts automatically while the app is open and continues in the background with an ongoing notification. Use **Stop listening** in that notification to stop the microphone service.
4. Open **Voice settings** once to enter an Anthropic API key. It is encrypted with Android Keystore and stored only on the device.
5. Say “Hey Friday” followed by a question or HUD color command. If you say only the wake phrase, FRIDAY listens for your request for a few seconds.

Wake-word recognition uses Android's on-device speech recognizer only; if the phone does not provide one, FRIDAY will not fall back to online recognition. Recognition is restarted between utterances and may use battery. Spoken questions and conversation context are sent to Anthropic to generate an answer. Conversation history remains in memory and is not saved between service sessions.

## Planned, permissioned integrations

- Gmail and Google Calendar through Google's sign-in and OAuth consent flows; changes should be confirmed before they are applied.
- Explicitly consented, on-device camera enrollment and recognition.
- User-approved app launching and task actions using supported Android APIs.
- Device-security checks that report observable signals without claiming to prove a phone is or is not hacked.

Android apps run in a security sandbox. FRIDAY cannot silently control every app or inspect the whole operating system, and no ordinary app can reliably detect every compromise. These capabilities require separate integrations, user-granted permissions, and device-specific testing; they are not included yet.
