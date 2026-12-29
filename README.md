# Jarvis AI Assistant (Android — Kotlin + Jetpack Compose)

Your personal Iron-Man-style Android AI voice assistant built with **Kotlin**, **Jetpack Compose**, **Android Accessibility Automation**, **Offline Hinglish/English/Hindi Command Engine**, and **Gemini AI** (using your own API key).

> Inspired by modern voice-driven Android AI assistants — built clean from scratch with zero licensing locks, zero third-party telemetry, and encrypted local API key storage (`Android Keystore` AES-256-GCM).

## Features
- **Glowing Animated Arc-Reactor HUD**: State-reactive canvas orb (`STANDBY`, `LISTENING`, `PROCESSING`, `SPEAKING`, `EXECUTING`, `ATTENTION`) with live microphone RMS waveform visualizer.
- **Gemini AI Brain + Tool Calling**: Enter your own free Gemini API key (`gemini-2.5-flash` / `2.0-flash` / `1.5-flash`) in **Settings**. Gemini replies naturally in Hinglish, English, or Hindi *and* can automatically trigger phone actions.
- **Offline Command Engine**: Works immediately with **zero internet & zero API key** for 22+ everyday actions:
  - Open any installed app (`"Open YouTube"`, `"WhatsApp kholo"`, `"Camera open karo"`)
  - Calls, SMS & WhatsApp deep links (`"Mom ko call karo"`, `"WhatsApp Rahul saying hello"`)
  - Flashlight (`"Flashlight on"` / `"Torch band karo"`)
  - Volume control (`"Volume 70%"`, `"Mute volume"`, `"Awaz badha do"`)
  - Alarms, Timers, Reminders & Quick Notes (`"Set timer 5 minutes"`, `"Remind me in 15 minutes to drink water"`, `"Note buy milk"`)
  - Google & YouTube search (`"Play lo-fi beats on YouTube"`, `"Search Google for weather Delhi"`)
  - Device info (`"Battery kitni hai"`, `"Time kya hua hai"`, `"Device status"`)
  - Settings panels (`"Open Wi-Fi"`, `"Bluetooth settings"`, `"Display brightness"`)
- **Hands-Free Accessibility Automation**: Optional `Jarvis Accessibility Service` for **Take Screenshot**, **Lock Screen**, **Home / Back / Recents**, **Scroll Up / Down**, **Notifications**, **Tap button by text**, and **Read Screen Aloud**.
- **Background Wake Word Service**: Optional foreground service listening for your custom wake word (default: `"jarvis"`).
- **Floating Jarvis Orb Overlay**: Optional draggable glowing orb over other apps.
- **Boss Lock Guardian**: Optional 4–6 digit PIN (SHA-256 hashed) + secret voice passphrase lock screen.
- **Self-Diagnostics**: Live health check for Mic, Notifications, Accessibility, Overlay, Speech STT/TTS, Indexed Apps, and Gemini API connectivity.

## Installing the APK on Your Phone
1. Copy `app/build/outputs/apk/debug/app-debug.apk` to your Android phone (Android 8.0+).
2. Tap the APK and allow **Install unknown apps** if prompted.
3. Open **Jarvis AI** and grant **Microphone** & **Notifications** permissions.
4. *(Optional — Full AI)* Go to **Settings → Gemini AI Brain**, paste your API key from Google AI Studio, tap **Save Key** → **Test AI**.
5. *(Optional — Hands-Free)* Enable **Accessibility**, **Overlay Permission**, **Wake Word Listener**, or **Boss Lock** in **Settings**.

## Building From Source
```bash
./gradlew testDebugUnitTest assembleDebug
```
The compiled debug APK will be at:
`app/build/outputs/apk/debug/app-debug.apk`

## Project Structure
- `app/src/main/java/com/myjarvis/assistant/core/CommandEngine.kt` — Offline Hinglish/English/Hindi parser
- `app/src/main/java/com/myjarvis/assistant/core/PhoneController.kt` — Android intents, torch, audio, apps, alarms, reminders
- `app/src/main/java/com/myjarvis/assistant/core/GeminiClient.kt` — Gemini REST client with structured action JSON
- `app/src/main/java/com/myjarvis/assistant/core/VoiceManager.kt` — `SpeechRecognizer` & `TextToSpeech` wrapper
- `app/src/main/java/com/myjarvis/assistant/service/` — `JarvisAccessibilityService`, `WakeWordService`, `FloatingOrbService`, `ReminderReceiver`, `BootReceiver`
- `app/src/main/java/com/myjarvis/assistant/data/` — Models & `Android Keystore` encrypted `JarvisStorage`
- `app/src/main/java/com/myjarvis/assistant/ui/` — Jetpack Compose theme, animated `JarvisOrb`, HUD, Commands, Notes, Settings, and Boss Lock screens
