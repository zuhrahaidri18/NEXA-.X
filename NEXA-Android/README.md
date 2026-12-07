# NEXA Android — Starter 1.0.0

A first native Android foundation for the NEXA personal assistant.

## Included in this starter
- Native Android app using Kotlin and Jetpack Compose.
- Dark interface with NEXA mark and four accent themes (gold, silver, blue, purple).
- Persian-first speech recognition request and spoken replies through Android SpeechRecognizer and TextToSpeech.
- Text input and a small Persian/English command router.
- Shortcuts/commands to open Camera, Android Settings, Wi-Fi settings, Bluetooth settings, YouTube, dialer, alarm setup, and Google web search.
- Microphone permission requested at runtime.
- GitHub Actions workflow to build a debug APK and publish it as the `NEXA-APK` artifact.

## Important current limitations
This is the first working foundation, not the complete assistant yet.
- `HEY NEXA` always-on wake-word detection is not included in this starter. It needs a separate, battery-conscious wake-word engine and foreground-service design.
- Offline speech recognition depends on whether the phone has a compatible offline Persian speech model installed. `EXTRA_PREFER_OFFLINE` is only a preference; Android/device services decide whether it is available.
- A ChatGPT-like online AI conversation needs a chosen AI service and a secure backend. No paid API, API key, or subscription is embedded in this project.
- Calls are not placed automatically; the dialer opens so the user can confirm. This is intentional for safety.
- SMS sending, reading notifications, contacts, and changing protected system toggles are not enabled yet; Android permissions and OS restrictions apply.

## Build
Open this repository in GitHub and push the project files to the `main` branch, or run the workflow manually from Actions. The workflow uses Java 17 and Gradle 8.9, then uploads `app/build/outputs/apk/debug/app-debug.apk` as an artifact named `NEXA-APK`.

## Technical baseline
- Android Gradle Plugin: 8.7.3
- Kotlin: 2.0.21
- Gradle: 8.9
- Compile SDK: 35
- Minimum SDK: 26 (Android 8.0)
- Java/Kotlin bytecode target: 17
