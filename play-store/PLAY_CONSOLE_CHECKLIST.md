# Google Play Console Submission Checklist — Dark Fader

Use this copy-paste reference to complete the **Dark Fader** (`com.cputoasters.darkfader`) submission in [Google Play Console](https://play.google.com/console).

## 1. App Details & Main Store Listing

- **App name** (≤ 30 chars): `Dark Fader`
- **Default language**: English (United States) — `en-US`
- **App or game**: App
- **Free or paid**: Free
- **Category**: Health & Fitness
- **Package name**: `com.cputoasters.darkfader`
- **Short description**: copy from `fastlane/metadata/android/en-US/short_description.txt`
- **Full description**: copy from `fastlane/metadata/android/en-US/full_description.txt`
- **Release notes (v1.0 / versionCode 1)**: copy from `fastlane/metadata/android/en-US/changelogs/1.txt`

### Graphics Assets
| Asset | File Path | Spec |
| --- | --- | --- |
| App icon | `fastlane/metadata/android/en-US/images/icon.png` | 512 × 512 PNG |
| Feature graphic | `fastlane/metadata/android/en-US/images/featureGraphic.png` | 1024 × 500 PNG |
| Phone screenshots (min 2) | `fastlane/metadata/android/en-US/images/phoneScreenshots/1.png`, `2.png` | Portrait PNG |
| 10-inch tablet screenshots | `fastlane/metadata/android/en-US/images/tenInchScreenshots/1.png`, `2.png` | Landscape PNG |

## 2. Privacy & App Content Declarations

- **Privacy policy URL**:
  `https://github.com/cputoaster/DarkFader/blob/main/PRIVACY_POLICY.md`
- **Ads**: No, my app does not contain ads.
- **App access**: All functionality is available without special access or login. (Tip: note for reviewers that Demo/Simulation Mode previews the dimming curve without needing physical BLE hardware.)
- **Content rating (IARC)**: Complete questionnaire (no violence, no user-generated content, no social features, no location sharing -> typically rated **Everyone** / **PEGI 3**).
- **Target audience**: Ages 18+ (or 13+; avoid selecting under-13 to avoid Families Policy requirements).
- **News app**: No.
- **Government app**: No.
- **Financial features**: None.

### Data Safety
- **Does your app collect or share any of the required user data types?** → **No**
  - Dark Fader does not even declare `INTERNET`.
  - Heart rate data from BLE sensors is processed exclusively in RAM in real time on the device.
  - Preferences (BPM limits, fade margin, last paired sensor MAC/name) are stored locally in `SharedPreferences`.

### Health Apps Declaration
- Select **Activity and fitness** (heart rate monitoring during indoor cycling/workouts).
- Confirm Dark Fader is **not** a medical device and does not diagnose, treat, or prevent any medical condition.

### Foreground Service Permissions (`FOREGROUND_SERVICE_CONNECTED_DEVICE`)
- **Use case**: Maintain an active Bluetooth LE GATT connection to the user's heart rate monitor (`0x180D` / `0x2A37`) while the user watches video in another app.
- **User-initiated**: Started explicitly when the user taps **Start Movie Dimmer** after granting Bluetooth and overlay permissions.
- **Visible control**: Ongoing notification shows live BPM, zone status, darkness %, and a **Stop Dimmer** button.
- **Demo video**: Record a short (~30–60s) screen recording showing:
  1. Granting Bluetooth + Display Over Other Apps permissions.
  2. Scanning/connecting a BLE HR sensor (or starting the dimmer with notification visible).
  3. Switching to another app while the notification remains visible.
  4. Tapping **Stop Dimmer** from the notification to stop the service.

### Special App Access (`SYSTEM_ALERT_WINDOW`)
- Dark Fader uses `TYPE_APPLICATION_OVERLAY` strictly to render a non-interactive, touch-passthrough black dimming scrim when the user's heart rate drifts outside their chosen target zone while watching video.
- When inside the target zone (or disconnected), the overlay window is completely removed from `WindowManager`.

## 3. Create Upload Keystore & Build Signed Release AAB

Generate a private upload keystore (keep it backed up and **never commit it**):

```bash
keytool -genkeypair -v \
  -keystore darkfader-upload.jks \
  -alias upload \
  -keyalg RSA -keysize 2048 -validity 10000
```

Create `keystore.properties` in the repo root (already listed in `.gitignore`):

```properties
storeFile=/absolute/path/to/darkfader-upload.jks
storePassword=YOUR_STORE_PASSWORD
keyAlias=upload
keyPassword=YOUR_KEY_PASSWORD
```

Build the signed Android App Bundle (`.aab`):

```bash
./gradlew bundleRelease
```

Upload the resulting bundle to **Release → Testing (Internal testing / Closed testing)** or **Production**:

```text
app/build/outputs/bundle/release/app-release.aab
```

> **Note:** Enable **Play App Signing** in Play Console (recommended/required for new apps). Google manages the final app signing key while your local `.jks` serves as the upload key.

## 4. Automated Upload via Google Play Developer API

After uploading the **first** signed `.aab` once manually in Play Console (required by Google to register `com.cputoasters.darkfader` for API access), use [`play-store/upload_play_store.py`](upload_play_store.py) with the local service account key (`.secrets/play-publisher-key.json`, gitignored):

```bash
# Upload store listing text + icon + feature graphic + phone/tablet screenshots
uv run play-store/upload_play_store.py --upload-metadata --upload-images

# Upload a future signed AAB to internal testing as a draft release
uv run play-store/upload_play_store.py --aab app/build/outputs/bundle/release/app-release.aab --track internal --release-status draft
```
