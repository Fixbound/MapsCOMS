# Privacy Policy — MapsCOMS

**Last updated:** December 2026

MapsCOMS is designed with a strict local-first, privacy-first architecture.

## 1. Data Collection and Network Usage

- **No Internet Permission:** MapsCOMS does not request the `INTERNET` permission. No data ever leaves your devices.
- **No Analytics or Tracking:** MapsCOMS contains zero analytics SDKs, crash-reporting servers, ads, or third-party trackers.
- **No Trip History Storage:** Active transit state is kept only in volatile memory during your trip and cleared automatically when navigation ends.

## 2. Permissions Used

### Phone App (`:app`)
- **Notification Access (`NotificationListenerService`):** Used solely to read active public transport navigation notifications posted by Google Maps (`com.google.android.apps.maps`). Notifications from all other apps are ignored immediately.
- **Foreground Service (`FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_CONNECTED_DEVICE`) & `BLUETOOTH_CONNECT`:** Keeps the companion bridge responsive while you are riding transit and relays updates to your paired Wear OS watch via the local Wearable Data Layer.
- **Post Notifications (`POST_NOTIFICATIONS`):** Displays the ongoing monitoring status notification and diagnostic test alerts.
- **Boot Completed (`RECEIVE_BOOT_COMPLETED`):** Restores background monitoring after a device reboot if enabled by the user.
- **Vibrate (`VIBRATE`):** Used for optional diagnostic alert testing on the phone.

### Wear OS App (`:wear`)
- **Vibrate (`VIBRATE`):** Delivers configurable haptic alerts when approaching your stop or arriving at your destination.
- **Post Notifications (`POST_NOTIFICATIONS`) & `USE_FULL_SCREEN_INTENT`:** Displays approaching-stop alerts and the ongoing trip pill (Now Bar / Ongoing Activity).
- **Wake Lock (`WAKE_LOCK`):** Briefly wakes the watch screen when a high-priority alighting alert arrives.

## 3. Diagnostic Exports

If you voluntarily use the **Redacted Notification Capture** or **Crash Log** export actions in Advanced Diagnostics, MapsCOMS redacts stop names and personal identifiers before copying or sharing text via Android's system share sheet. Nothing is sent automatically.

## 4. Contact

For privacy questions or security reports, please open an issue on the project repository:
https://github.com/Fixbound/MapsCOMS/issues
