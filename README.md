# Call Recorder (Android)

An Android app that **attempts** to record both sides of a phone call using the
device's call audio stream, with automatic fallback to weaker sources.

## What it does

- **Auto-records calls** and labels each recording with its source:
  - Cellular calls (via `PHONE_STATE`) → **Phone**
  - WhatsApp / WhatsApp Business → **WhatsApp**
  - Google Meet / Gmail calls → **Google Meet / Email call**
  - Telegram, Signal, other VoIP apps → **Telegram**, **Signal**, **VoIP: <app>**
    (VoIP detection needs **Notification access**.)
- Tries audio sources in this order, keeping the first that starts *and* captures
  real audio (not silence):
  1. `VOICE_CALL` — both sides (uplink + downlink)
  2. `VOICE_DOWNLINK` — remote party only
  3. `VOICE_COMMUNICATION` — VoIP path
  4. `MIC` — plain microphone (works on speakerphone)
- Saves `.m4a` (AAC) files to app-specific storage; metadata in a Room database.
- **30-day retention**: older recordings are deleted on app open, after each
  recording, and after reboot. Per-item delete and "Clear all" too.
- Recordings list with source badges, All / Phone / WhatsApp / VoIP filter, and
  search; player sheet with play/pause/seek, share, delete.
- Manual **Record now / Stop**, auto-record toggle, preferred-source picker,
  optional beep, onboarding with permissions + legal-consent notice.

## ⚠️ The important reality (read this)

Google deliberately restricts call recording:

- **Android ≤ 9:** `VOICE_CALL` often works — you may get both sides.
- **Android 10 (2019):** `VOICE_CALL` / `VOICE_DOWNLINK` / `VOICE_UPLINK` were
  blocked for normal apps. They require a **privileged/system** signature.
- **Android 11+:** the old Accessibility-service workaround was also removed.

So on a **stock, non-rooted Android 10+ phone**, `VOICE_CALL` will throw or
produce silence, and this app will fall back to `MIC` — which only captures the
other party when the call is on **speakerphone**.

Where full both-sides recording *does* work with this app:
- Some OEM ROMs (older Samsung/Xiaomi/Huawei, certain regions) still expose the
  call stream.
- **Rooted** devices (grant the app the microphone/`CAPTURE_AUDIO_OUTPUT` access
  via a Magisk module or by making it a system app under `/system/priv-app`).

This is a platform limit, not a bug in the code. There is no reliable, official
way for a regular installed app to capture the remote party on modern Android.

## ⚖️ Legal

Recording a call without the other party's consent is illegal in many places
(two-party-consent US states, most of the EU, and others). You are responsible
for complying with the law where you and the other party are located.

## Build the APK

You need **Android Studio** (easiest) or a JDK 17 + Android SDK.

### Option A — Android Studio (recommended)
1. Open Android Studio → **Open** → select this `CallRecorder` folder.
2. Let it sync Gradle (it downloads the SDK/build-tools automatically).
3. **Run ▶** on a connected phone, or **Build → Build APK(s)**.
4. The debug APK lands in `app/build/outputs/apk/debug/app-debug.apk`.

### Option B — command line
1. Install JDK 17 and the Android SDK (platform 34 + build-tools 34).
2. Create `local.properties` in this folder with:
   ```
   sdk.dir=/absolute/path/to/Android/sdk
   ```
3. Build:
   ```
   ./gradlew assembleDebug
   ```
4. Install to a plugged-in phone:
   ```
   ./gradlew installDebug
   ```

## Using it on a phone

1. Install the APK (enable "install from unknown sources" for sideloading).
2. Open the app and grant **Microphone** and **Phone** permissions, and allow
   notifications.
3. Leave "Record calls automatically" on, or use **Record now** during a call.
4. For the best chance of capturing the other party on Android 10+, turn on
   **speakerphone**.

## Project layout

```
app/src/main/java/com/example/callrecorder/
  CallRecorderApp.kt        App class: DB, repository, prefs; retention on start
  MainActivity.kt           Compose root: onboarding / home / settings
  recorder/
    CallRecorderService.kt  Foreground service; MediaRecorder + source fallback
    CaptureSource.kt        Ordered audio-source chain
    RecorderState.kt        Live recorder status (StateFlow)
    RecorderNotifications.kt
  detect/
    PhoneStateReceiver.kt   Cellular calls -> "Phone"
    CallNotificationListener.kt  VoIP calls from ongoing-call notifications
    VoipApps.kt             Package -> label mapping
    CallEvents.kt, CallTracker.kt, DetectedCall.kt, BootReceiver.kt
  data/                     Room entity/DAO/DB, repository, prefs
  ui/                       Compose screens: onboarding, home + player, settings
  util/                     Permissions, formatting
```
