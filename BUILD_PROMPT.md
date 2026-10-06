# Build Prompt — Android Call Recorder with Source Labels

Paste everything below into your AI coding agent (Antigravity / Claude Code).
It is written as an implementation brief. Follow it end to end and ask me only
if a decision is genuinely blocked.

---

## 1. Goal

Build a **native Android app in Kotlin** that records phone calls and VoIP calls,
keeps recordings from the **last 30 days**, and clearly **labels each recording
with its source** (Phone / WhatsApp / other VoIP app) so the user always knows
where a recording came from.

Deliver a project that opens in Android Studio and builds a debug APK with
`./gradlew assembleDebug`.

## 2. Read this first — Android platform reality (implement accordingly, do not fake it)

Do NOT claim capabilities the OS forbids. Build the realistic behavior below.

- **Cellular (native) calls, both sides:** `MediaRecorder` with
  `AudioSource.VOICE_CALL` works on Android ≤ 9 and some OEM ROMs, but is
  **blocked on stock Android 10+** for non-system, non-root apps. Attempt it
  first, then fall back.
- **WhatsApp / VoIP / "email" (Google Meet, Gmail, etc.) calls:** their audio is
  NOT on the telephony path. `AudioPlaybackCapture` (Android 10+) cannot capture
  voice-communication audio (the OS excludes it and apps can opt out). So the
  **only universally working capture method for both cellular and VoIP is the
  microphone with the call on speakerphone** — this records your voice plus the
  other party through the speaker.
- **Conclusion for capture:** implement a single recorder that tries, in order,
  `VOICE_CALL` → `VOICE_DOWNLINK` → `VOICE_COMMUNICATION` → `MIC`, keeping the
  first source that actually starts. On modern stock devices this lands on `MIC`;
  the app must tell the user speakerphone gives the best result.
- **This is a documented OS limitation, not a bug.** Surface it honestly in an
  in-app "How recording works" note. True both-sides on modern stock Android
  needs root or a system-app install — out of scope for a normal APK.

## 3. Source detection & labeling (core feature)

The recorder is one mechanism; the **label** comes from detecting what kind of
call is active. Implement this detection layer:

- **Native/cellular call** → detect via `TelephonyManager` /
  `BroadcastReceiver` on `PHONE_STATE` (OFFHOOK/IDLE). Label: **"Phone"**.
  When possible, capture the phone number from the call (may be null on newer
  Android without extra permissions — store what's available).
- **VoIP calls (WhatsApp, Google Meet, Gmail/"email" calls, Telegram, Signal,
  etc.)** → these do not fire `PHONE_STATE`. Detect them with a
  **`NotificationListenerService`**: when an ongoing-call notification is posted
  by a known VoIP package, an active VoIP call is in progress. Map the posting
  package name to a friendly label:
  - `com.whatsapp` → **"WhatsApp"**
  - `com.google.android.apps.tachyon` / `com.google.android.gm` /
    `com.google.android.apps.meetings` → **"Google Meet / Email call"**
  - `org.telegram.messenger` → **"Telegram"**, `org.thoughtcrime.securesms` →
    **"Signal"**, else → **"VoIP: <app name>"**.
  - Also cross-check `AudioManager.mode == MODE_IN_COMMUNICATION` to confirm an
    active voice call before recording.
- **Fallback label** when the source can't be determined but a call is active →
  **"Unknown call"**.
- Store the resolved label + package + a source-type enum
  (`PHONE`, `WHATSAPP`, `VOIP`, `UNKNOWN`) on every recording.
- The user must grant **Notification access** for VoIP labeling/auto-record;
  guide them to the settings screen for it. If not granted, the app still
  records cellular calls and manual recordings, just without VoIP auto-labels.

## 4. Features

1. Auto-record calls (toggle in settings). Foreground service owns the recorder
   for the duration of a call; start on call-active, stop on call-end.
2. Manual "Record now / Stop" button for any call the user is on.
3. Every recording saved with metadata: source type + label, contact/number if
   available, start time, duration, file path, file size.
4. **30-day retention:** on app open and after each recording, auto-delete any
   recording (file + DB row) older than 30 days. Also expose a manual "Clear all"
   and per-item delete.
5. Recordings list, newest first, each row showing:
   - a **colored source badge/label** (Phone / WhatsApp / Google Meet-Email / …),
   - contact or number (or "Unknown"),
   - date & time, duration, size.
6. Filter/segmented control to view: **All / Phone / WhatsApp / VoIP**.
7. In-app playback (play/pause/seek) and share/export a recording.
8. Search recordings by number/contact/label.
9. First-run onboarding that requests permissions and explains the speakerphone
   caveat and the legal-consent warning.

## 5. Data model (use Room)

`Recording` entity:
```
id: Long (auto)
filePath: String
sourceType: enum { PHONE, WHATSAPP, VOIP, UNKNOWN }
sourceLabel: String        // e.g. "WhatsApp", "Google Meet / Email call"
sourcePackage: String?     // e.g. "com.whatsapp"
contactOrNumber: String?   // null if unavailable
startedAt: Long (epoch ms)
durationMs: Long
sizeBytes: Long
```
Room DAO: insert, query all ordered by startedAt desc, query by sourceType,
delete by id, delete where startedAt < (now - 30 days).

## 6. Screens (Jetpack Compose, Material 3)

- **Onboarding / Permissions:** explains what the app does, the speakerphone
  limitation, and the legal note; buttons to grant Microphone, Phone, Post
  Notifications, and to open Notification-access settings.
- **Home / Recordings list:** top bar with app name + settings icon; segmented
  filter (All/Phone/WhatsApp/VoIP); search field; list of recordings with source
  badges; empty state.
- **Player screen or bottom sheet:** waveform or simple seekbar, play/pause,
  share, delete, and full metadata including the source label.
- **Settings:** auto-record toggle; preferred audio source picker; "How
  recording works" explainer; retention info (fixed 30 days); Notification-access
  shortcut; Clear-all.

## 7. Permissions (AndroidManifest)

- `RECORD_AUDIO`, `READ_PHONE_STATE`, `FOREGROUND_SERVICE`,
  `FOREGROUND_SERVICE_MICROPHONE`, `POST_NOTIFICATIONS`,
  `RECEIVE_BOOT_COMPLETED`.
- `BIND_NOTIFICATION_LISTENER_SERVICE` on the NotificationListenerService.
- Request runtime permissions with the Activity Result API; guide the user to
  the special Notification-access settings screen (can't be granted via a normal
  dialog).

## 8. Architecture / tech

- Kotlin, Jetpack Compose + Material 3, minSdk 24, targetSdk 34, JDK 17.
- MVVM: ViewModel + StateFlow, Repository over Room DAO + file storage.
- Recording engine: a `CallRecorderService` (foreground, type microphone) that
  wraps `MediaRecorder` with the source-fallback chain from §2, writing AAC/.m4a
  to app-specific external storage (`getExternalFilesDir`), so no storage
  permission is needed.
- Call detection: `PHONE_STATE` BroadcastReceiver + `NotificationListenerService`
  feed a single "call started/ended (source=X)" event to the service.
- Gradle Kotlin DSL; include the Gradle wrapper so `./gradlew assembleDebug`
  works out of the box.

## 9. Legal / consent (must be in the app)

Show a one-time consent-warning dialog and a persistent note in Settings:
recording calls without the other party's consent is illegal in many
jurisdictions (two-party-consent US states, most of the EU, and others); the
user is responsible for compliance. Optionally offer a "play a recording beep"
setting.

## 10. Known limitations to surface honestly in-app (do not hide these)

- On stock Android 10+, both-sides capture usually requires **speakerphone**.
- VoIP labeling/auto-record needs **Notification access** granted.
- Some OEMs kill background services; recommend disabling battery optimization
  for the app.
- No root, no system-app tricks — this is a normal installable APK.

## 11. Acceptance criteria

- Builds to a debug APK; installs on a phone.
- Making a cellular call auto-creates a recording labeled **"Phone"**.
- A WhatsApp call (with Notification access granted, on speakerphone) creates a
  recording labeled **"WhatsApp"**.
- List filters by source and shows correct badges, times, durations, sizes.
- Recordings older than 30 days are automatically removed.
- Playback, delete, and share all work.
- Onboarding requests all needed permissions and shows the speakerphone + legal
  notes.
```
