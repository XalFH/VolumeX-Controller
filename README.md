# Volume Controller

**Your Volume, Your Control.**

A lightweight, offline-first native Android application built with Kotlin, Jetpack Compose, and Material Design 3 to manage device audio volumes without relying on physical volume buttons.

## App Info
- **App Name:** Volume Controller
- **Application ID (Package Name):** `com.volumex.controller`
- **Minimum Android Version:** Android 8.0 (API 26)
- **Category:** Tools / Utilities
- **Version:** 1.0.0

## Implemented Features
1. **Main Dashboard**
   - Clean light minimal interface (slate white with subtle blue accent; Dark and System modes available in Settings).
   - Simple horizontal **Media Volume** slider card with live percentage readout and accessible Volume Down (`−`), Mute/Unmute (with previous-level restore), and Volume Up (`+`) buttons.
   - Real-time bidirectional sync with physical hardware volume buttons and system audio changes (`BroadcastReceiver` + `ContentObserver`).
   - All six audio channels as clean, uniform horizontal slider cards: **Media**, **Ringtone**, **Notification**, **Alarm**, **System**, and **Call**.
   - Clear inline explanations when Android restricts fixed output volume, minimum in-call levels, or Do Not Disturb (DND) changes.
2. **Floating Volume Controller** *(optional)*
   - Draggable light minimal floating bubble rendered above other apps via `WindowManager` (`TYPE_APPLICATION_OVERLAY`).
   - Tap to expand a matching light compact panel with `−`, Mute/Unmute, `+`, live percentage bar, Open App, and Close controls.
   - Remembers last dragged `(x, y)` position, customizable size (`48–72 dp`), and opacity (`35–100%`).
   - Gracefully stays disabled if overlay permission is denied.
3. **Persistent Notification Controls** *(optional)*
   - Ongoing low-importance notification displaying live Media volume percentage and progress bar.
   - Direct action buttons: **Down**, **Mute/Unmute**, and **Up** via `VolumeActionReceiver`.
   - Foreground Service declared with `foregroundServiceType="specialUse"` for Android 14+ compliance.
4. **Quick Settings Tile**
   - Official `TileService` showing live Media volume percentage in the subtitle (Android 10+).
   - One-tap add prompt on Android 13+ (`StatusBarManager.requestAddTileService`) plus step-by-step manual guide.
5. **Volume Presets**
   - Built-in presets: **Silent Mode**, **Normal Mode**, **Maximum Volume**, **Night Mode**, and **Custom Mode**.
   - Create, edit, and delete custom presets, copy current device volumes, and apply with one tap.
   - Stored locally via Jetpack DataStore Preferences (`org.json`, zero extra serialization libraries).
6. **Settings**
   - Floating Controller toggle, size slider, opacity slider with live light bubble preview, Persistent Notification toggle, Quick Settings Tile setup, optional DND Policy Access link, **Light (default) / Dark / System** theme selector, Vibration Feedback toggle, Reset App Settings, About Application, and Privacy Policy.

## Permissions & Purposes
- `SYSTEM_ALERT_WINDOW` — Optional; required only if you enable the draggable floating volume button.
- `FOREGROUND_SERVICE` & `FOREGROUND_SERVICE_SPECIAL_USE` — Keeps user-enabled persistent notification and floating volume overlay running reliably on Android 14+.
- `POST_NOTIFICATIONS` — Optional runtime permission on Android 13+ required to display persistent notification controls.
- `VIBRATE` — Optional light haptic pulse when tapping volume buttons (can be turned off in Settings).

**Zero unnecessary permissions:** No internet, camera, microphone, location, contacts, storage, or accessibility permissions are requested.

## Known Android Limitations
- **Do Not Disturb (DND):** Android restricts silencing/un-silencing Ringtone, Notification, and System streams without explicit Notification Policy access. The app prompts you cleanly rather than failing silently.
- **Call Volume:** Android enforces a non-zero minimum in-call voice volume on most phones, and some devices restrict changes outside an active call.
- **Hardware Fixed Volume:** On HDMI/TV outputs with fixed audio (`AudioManager.isVolumeFixed`), sliders are disabled with an explanatory message.
- **OEM Linked Streams:** On some devices, Android links Ringtone and Notification volume streams together.

## Building & Installing the APK
```bash
# Build debug APK (signed with debug keystore)
./gradlew :app:assembleDebug
# Output: app/build/outputs/apk/debug/app-debug.apk

# Build release APK (unsigned if release keystore env vars are not set)
./gradlew :app:assembleRelease
# Output: app/build/outputs/apk/release/app-release.apk (or app-release-unsigned.apk)

# Run local JVM / Robolectric unit tests
./gradlew :app:testDebugUnitTest
```

### Installing on an Android Device
1. Transfer `app-debug.apk` (or your signed release APK) to your phone.
2. Tap the APK file and allow **Install unknown apps** if prompted.
3. Open **Volume Controller** and optionally enable Floating Controller, Persistent Notification, or the Quick Settings Tile.

### Signing a Release APK Manually
When building outside AI Studio with your own keystore:
```bash
keytool -genkey -v -keystore my-upload-key.jks -keyalg RSA -keysize 2048 -validity 10000 -alias upload
export KEYSTORE_PATH=/path/to/my-upload-key.jks
export STORE_PASSWORD=<your-store-password>
export KEY_PASSWORD=<your-key-password>
./gradlew :app:assembleRelease
```
Never commit `.jks` files or signing passwords to version control.
