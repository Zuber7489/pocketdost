# Pocket Dost — Kiki (Android · Kotlin · Jetpack Compose · Rive)

Native Android app for **Kiki**, a voice-first pocket companion powered by **Gemini 3.8 Live** and **Rive**.

## Tech Stack
- **Language:** Kotlin 2.0
- **UI:** Jetpack Compose + Material 3 + Lifecycle ViewModel
- **Character Animation:** Rive Android (`app.rive:rive-android:9.6.0`) with Compose Canvas fallback
- **Voice & AI:** Gemini 3.8 Live API over OkHttp WebSocket (`16kHz` PCM mic capture + `24kHz` PCM playback + barge-in interruption) & `gemini-2.5-flash` text fallback

## Setup in Android Studio
1. Open `c:\zuberprojects\pocketdost` in **Android Studio**.
2. Your `GEMINI_API_KEY` is already configured in `.env` and automatically injected into `BuildConfig.GEMINI_API_KEY` by `app/build.gradle.kts`.
3. **(Optional) Add your Rive file:**
   - Place your `.riv` file at `app/src/main/res/raw/kiki.riv`.
   - Name the state machine `State Machine 1` with inputs:
     - `mood_index` (Number `0`–`6`: `0=happy`, `1=excited`, `2=listening`, `3=thinking`, `4=comforting`, `5=sleepy`, `6=playful`)
     - `is_listening` (Boolean)
     - `is_speaking` (Boolean)
   - If `kiki.riv` is not present, the app automatically renders the built-in Jetpack Compose animated Kiki fallback.
4. Sync Gradle and Run on an Android device or emulator (API 26+).
