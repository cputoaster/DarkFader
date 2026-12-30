# Privacy Policy for Dark Fader

**Effective Date:** December 30, 2026

Dark Fader (`com.cputoasters.darkfader`) is an open-source Android app designed to help you stay within your target heart-rate zone while watching video on an exercise bike or trainer.

## Summary

**Dark Fader does not collect, store on servers, transmit, or share any personal or health data.** Everything happens locally on your Android device.

## Data Processed On-Device Only

- **Heart rate measurements (Bluetooth LE):** When you connect a Bluetooth LE heart rate monitor (service `0x180D` / characteristic `0x2A37`), live BPM values, optional skin-contact indicators, and battery levels (`0x180F` / `0x2A19`) are read in real time exclusively in memory to drive the dimming overlay and notification. Heart rate history is not recorded or saved.
- **Local app preferences:** Your lower and upper BPM limits, fade-to-black margin, directional cue toggle, and the name/address of your last paired heart rate sensor are stored locally in Android `SharedPreferences` on your device so they persist between sessions. You can clear this data at any time by clearing the app's storage or uninstalling the app.

## No Network, Ads, or Analytics

- Dark Fader does **not** request the `INTERNET` permission.
- Dark Fader contains **no** analytics SDKs, crash reporters, advertising networks, or third-party tracking libraries.
- No data is ever sold, shared, or transferred to any third party.

## Permissions Used

- **Bluetooth (`BLUETOOTH_SCAN` with `neverForLocation`, `BLUETOOTH_CONNECT`):** Used solely to discover and connect to standard Bluetooth LE heart rate monitors. Location access is never requested.
- **Display over other apps (`SYSTEM_ALERT_WINDOW`):** Used solely to display the dimming scrim over other apps when your heart rate moves outside your target zone.
- **Foreground service (`FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_CONNECTED_DEVICE`):** Keeps the Bluetooth heart rate connection and dimming monitor running while you watch video in another app.
- **Notifications (`POST_NOTIFICATIONS`):** Displays the ongoing status notification with live BPM and a **Stop Dimmer** button.

## Contact

Dark Fader is developed by `cputoaster`. For questions, privacy inquiries, or issues, please open an issue at:

https://github.com/cputoaster/DarkFader/issues
