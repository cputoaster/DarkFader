# Dark Fader

An Android app that helps you stay in your target heart-rate zone while watching movies on an exercise bike or trainer. Connect any standard Bluetooth LE heart rate monitor, set your lower and upper BPM limits, and start watching in your favorite video app—if your pulse drifts outside your zone, the screen smoothly fades toward black.

## How It Works

```text
Darkness
  100%  |█████████\                                   /█████████|
        |          \        Normal Brightness        /          |
    0%  |           \_______________________________/           |
        +-------------------------------------------------------+ BPM
          lower-fade   lower                 upper   upper+fade
```

- **Inside your target zone (`lower..upper`)**: 0% darkness. The overlay window is completely detached so it does not interfere with video playback.
- **Outside your target zone**: Linearly fades to black over the configurable **Fade-to-Black Margin** (default: **10 bpm**, adjustable from 1–30 bpm).
  - Example with defaults (`120–155 bpm`, fade `10 bpm`): `115 bpm` = 50% dark, `≤ 110 bpm` or `≥ 165 bpm` = 100% dark.
- **No signal / disconnected**: Automatically returns to 0% darkness so your screen never gets stuck black.

## Features

- **Standard Bluetooth LE Heart Rate (`0x180D` / `0x2A37`)**: Works with Polar, Garmin, Wahoo, Coospo, Scosche, Magene, Coros, Suunto, and any other BLE heart rate strap or optical armband broadcasting the standard Bluetooth Heart Rate Service.
- **Battery & Skin Contact**: Displays sensor battery level (`0x180F` / `0x2A19`) and skin contact status when reported by the sensor.
- **Adaptive Tablet & Phone UI**: Dark Material 3 Jetpack Compose interface with a two-column layout on tablets/landscape screens and a single-column layout on phones/portrait screens.
- **Fade Curve Visualization**: Live BPM readout, zone badge, and gradient curve bar showing your exact position relative to your target and blackout thresholds.
- **Configurable Limits & Fade Margin**: Dual-thumb range slider plus precision `−5 / −1 / +1 / +5` stepper controls for lower limit, upper limit, and fade-to-black margin.
- **Optional Low-Glare Cue**: Subtle directional prompt (`Pedal faster` / `Ease off`) while the screen is darkened, plus a subtle stop hint when nearly black.
- **Demo / Simulation Mode**: Built-in heart rate simulator so you can test the dimmer overlay without wearing a sensor.
- **Auto-Reconnect & Persistence**: Saves your limits, preferences, and last paired sensor, and reconnects with exponential backoff if the link drops briefly.
- **Foreground Service with Quick Stop**: Persistent low-priority notification showing live BPM, zone status, darkness %, and a **Stop Dimmer** button.

## Requirements

- Android 12+ (`minSdk = 31`)
- A Bluetooth LE heart rate monitor broadcasting standard Heart Rate Service (`0x180D`)
  - *Tip for optical armbands like the Polar Verity Sense*: make sure the sensor is in **Heart Rate broadcast mode** (not recording/swim mode).

## Building from Source

Requires JDK 17 and the Android SDK (API 36).

```bash
# Run unit tests
./gradlew testDebugUnitTest

# Build debug APK
./gradlew assembleDebug
```

The debug APK is generated at:

```text
app/build/outputs/apk/debug/app-debug.apk
```

### Install on a Device

With USB or wireless debugging enabled:

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## Permissions

| Permission | Why it's needed |
| --- | --- |
| **Nearby Devices (`BLUETOOTH_SCAN`, `BLUETOOTH_CONNECT`)** | Scan for and connect to BLE heart rate monitors (`neverForLocation` flag set—no location access requested). |
| **Display Over Other Apps (`SYSTEM_ALERT_WINDOW`)** | Render the dimming scrim over video apps when your heart rate leaves the target zone. |
| **Notifications (`POST_NOTIFICATIONS`)** | Display live BPM status and the quick **Stop Dimmer** action while running in the background. |

## Note on DRM Video Apps

Dark Fader uses a standard Android `TYPE_APPLICATION_OVERLAY` window with `FLAG_NOT_FOCUSABLE` and `FLAG_NOT_TOUCHABLE`. When your heart rate is in range, the overlay window is completely removed. Depending on device hardware and Android version, some DRM-protected video streams (Widevine L1) may interact differently with system overlays—test with your preferred video app using Demo Mode first.

## Project Structure

```text
app/src/main/kotlin/com/cputoasters/darkfader/
├── MainActivity.kt               # Edge-to-edge activity hosting the Compose UI
├── DarkFaderApp.kt               # Application holding the session repository
├── ble/
│   ├── BleHeartRateManager.kt    # BLE scanning, GATT lifecycle, battery read, auto-reconnect
│   └── HeartRatePacketParser.kt  # Bluetooth SIG 0x2A37 parser (uint8/uint16 + contact bits)
├── data/
│   ├── PulsePreferences.kt       # SharedPreferences persistence
│   └── PulseSessionRepository.kt # Reactive state & simulation coordinator
├── model/
│   └── PulseModels.kt            # Config, state models, and DimmingCalculator
├── overlay/
│   └── DimOverlayController.kt   # Animated scrim & cue overlay controller
├── service/
│   └── PulseDimmerService.kt     # Foreground service & notification controls
└── ui/
    ├── DarkFaderScreen.kt        # Adaptive Material 3 Compose UI
    └── theme/                    # Dark theme & typography
```

## Google Play Store & Privacy

- [Privacy Policy](PRIVACY_POLICY.md) — 100% offline, zero data collection, no internet permission.
- [Play Console Submission Checklist](play-store/PLAY_CONSOLE_CHECKLIST.md) — store listing metadata, compliance declarations, and signed `.aab` build instructions.
- Store listing metadata, graphics, and screenshots live under [`fastlane/metadata/android/en-US/`](fastlane/metadata/android/en-US/).

## License

This project is licensed under the [MIT License](LICENSE).
