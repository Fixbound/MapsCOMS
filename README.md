# MapsCOMS

**Phone + Wear OS companion app for Google Maps public transport navigation.**

MapsCOMS passively reads your active Google Maps public transport notifications on Android and mirrors real-time stops, ETA, line badges, and proactive haptic alighting alerts straight to your Wear OS smartwatch — **100% locally, with zero internet permission**.

![MapsCOMS Hero Showcase](docs/showcase/hero-showcase.jpg)

---

## Features

- **Real-Time Transit Mirroring:** Reads active Google Maps bus, subway, and train notifications via `NotificationListenerService` and syncs them over the local Wearable Data Layer.
- **Glanceable Wear OS UI:** Pure-black OLED watch interface with live stop timeline, walking/boarding/riding/transfer legs, stalled/tunnel detection, and Always-On Display (Ambient Mode).
- **Proactive Customizable Haptic Alerts:** Configure the alert threshold (`1`, `2`, `3` stops or disabled), vibration waveform (`Gentle`, `Standard`, `Strong`, `Continuous`), and screen-off presentation mode (`Wake 8s`, `Stay Foreground`, `Notification Only`). Respects Wear OS Do Not Disturb.
- **Wear OS Tile & Now Bar:** Includes a glanceable carousel Tile (`TransitTileService`) and `OngoingActivity` status pill (Samsung One UI Watch Now Bar).
- **Animated Interactive Onboarding:** Guided 4-step setup with live haptic waveform visualizer, alert customization, and one-tap permission & Samsung battery configuration.
- **Privacy First:** Zero `INTERNET` permission, zero analytics, zero trip history storage. See [PRIVACY.md](PRIVACY.md).
- **Bilingual (EN / ES):** Full English and Spanish localization for both phone and watch apps.

![MapsCOMS Wear OS States](docs/showcase/watch-states.jpg)

---

## Architecture

Multi-module Gradle project written in Kotlin 2.1 + Jetpack Compose + Hilt:

| Module | Role | Target / Min SDK |
|---|---|---|
| `:shared` | Pure Kotlin JVM module: `TransitData`, `AppSettings`, `TransitDataParser`, Wearable Data Layer contracts & line color utilities | JVM 21 |
| `:app` | Android phone app: `TransitNotificationListenerService`, `TransitForegroundService`, `WearDataSender`, animated onboarding & Material 3 Settings UI | Min 33 / Target 36 |
| `:wear` | Wear OS watch app: `WearDataListenerService`, `VibrationAlertManager`, `TransitTileService`, `OngoingTripNotificationManager` & Compose for Wear OS UI | Min 34 / Target 36 |

Tested on **Samsung Galaxy S22+ (One UI 8 / Android 16)** and **Samsung Galaxy Watch7 (One UI 8 Watch / Wear OS 6)**.

---

## Installation

> [!IMPORTANT]
> Both the phone APK (`:app`) and the watch APK (`:wear`) **must be signed with the exact same keystore** so Google Play Services Wearable Data Layer allows them to communicate.

### Option 1: GitHub Releases
1. Download `mapscoms-phone-vX.Y.Z.apk` and `mapscoms-wear-vX.Y.Z.apk` from [Releases](https://github.com/Fixbound/MapsCOMS/releases).
2. Install the phone APK on your Android phone.
3. Sideload the watch APK onto your Wear OS watch via ADB (`adb install mapscoms-wear-vX.Y.Z.apk`).

### Option 2: Build from Source
Requires **JDK 21** and **Android SDK 36**.

```bash
# Run all unit tests
./gradlew :shared:test :app:testDebugUnitTest :wear:testDebugUnitTest

# Build debug APKs
./gradlew :app:assembleDebug :wear:assembleDebug

# Build minified release APKs (configure keystore.properties or MAPSCOMS_KEYSTORE_* env vars)
./gradlew :app:assembleRelease :wear:assembleRelease
```

---

## First-Time Setup & Samsung Battery Tips

1. Open **MapsCOMS** on your phone and complete the animated onboarding tutorial.
2. Grant **Notification Access** (`Settings → Security & privacy → Notification access → MapsCOMS`).
3. On **Samsung Galaxy** devices, prevent One UI from killing the background bridge:
   - `Settings → Battery → Background usage limits → Never auto sleeping apps → Add MapsCOMS`
   - `App info → Battery → Unrestricted`
4. Start any public transport navigation in **Google Maps** — your watch updates automatically.

---

## Roadmap (`v1.1.0`)

- Watch Face Complication (`TransitComplicationService`)
- On-watch `DiagnosticScreen`
- Instrumented UI tests (`androidTest`)
- Google Play Store distribution track

---

## License

Licensed under the [MIT + No Capture License (MITNC-1.1)](LICENSE) (`LicenseRef-MITNC-1.1`, source-available, not OSI Open Source).
