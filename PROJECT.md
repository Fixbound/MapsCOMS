# MapsCOMS — Companion Navigation for Public Transport

## 1. Project Title

**MapsCOMS** (Maps Companion Service) — Android Phone and Wear OS Companion App for Public Transport Navigation

## 2. Overview / Problem Statement

Google Maps on Android provides real-time public transport navigation information including current stop, next stop, remaining stops, ETA, and arrival alerts. This information displays prominently on the phone screen during active navigation. However, Wear OS does not surface this information on the smartwatch, and it does not trigger haptic or notification alerts to remind the user to prepare for or exit the vehicle.

Passengers using a Samsung Galaxy Watch while riding public transport must constantly check their phone to know their current position in the route. This creates friction, distraction, and risk of missing stops — especially in crowded conditions or when the phone is not readily accessible.

MapsCOMS solves this by reading Google Maps navigation notifications on the phone, extracting structured transit data, and pushing it to the Wear OS watch for passive display and proactive alerts.

## 3. Goals and Non-Goals

### Goals

1. Display the user's current stop, next stop, remaining stops, and ETA on the Wear OS watch during active Google Maps public transport navigation.
2. Trigger a vibration alert when the user is approaching their destination (configurable threshold, default: 2 stops remaining).
3. Provide a phone-side settings interface to configure alert preferences, permissions, and service status.
4. Operate reliably on the target devices — Samsung Galaxy S22+ running One UI 8 (Android 16, API 36) and Samsung Galaxy Watch7 running One UI 8 Watch (Wear OS 6, API 36) — while maintaining a minimum supported floor of Android 13 (API 33) and Wear OS 5 (API 34).
5. Require no third-party transit APIs or manual route input — the app passively reads Google Maps navigation state.

### Non-Goals

1. Building a full transit navigation app from scratch. The app does not plan routes or search for destinations.
2. Supporting transit apps other than Google Maps.
3. Providing turn-by-turn walking directions at the destination.
4. Supporting devices older than Android 13 (API 33) or Wear OS 5 (API 34).
5. Offering offline route caching or trip history storage.

## 4. Target Devices and OS Versions

| Device | Model | OS Version | Android API Level |
|--------|-------|------------|-------------------|
| Phone (target) | Samsung Galaxy S22+ | One UI 8 (Android 16) | API 36 |
| Watch (target) | Samsung Galaxy Watch7 | One UI 8 Watch (Wear OS 6) | API 36 |

**Minimum supported versions:** Android 13 (API 33) for the phone app, Wear OS 5 (API 34) for the watch app.

**Tested and targeted versions:** Android 16 (API 36) on Galaxy S22+, Wear OS 6 (API 36) on Galaxy Watch7. All development and testing should be performed on these target devices. <!-- TODO: verify Android 16 notification behavior on actual device -->

## 5. Chosen Approach: Reading Google Maps Notifications

### Approach 1 — NotificationListenerService (Selected)

The phone app uses `NotificationListenerService` (NLSS) to observe notifications posted by Google Maps during active public transport navigation. Google Maps posts structured notifications containing stop information, ETA, and route status. The app filters these notifications, parses the relevant data, and sends it to the Wear OS watch via the Wearable Data Layer API.

**Rationale:**
- No third-party transit APIs required.
- Country-agnostic: relies entirely on Google Maps data, which works globally.
- Avoids reverse-engineering Google Maps' internal APIs or requiring root access.
- Uses standard Android APIs available since API 18 (NLSS) and API 20 (Wearable Data Layer).

**Key constraint:** The notification format used by Google Maps is not part of the public Android API. It may change with Google Maps updates. The parsing logic must be resilient to format changes and include fallback behavior.

## 6. Core Features (MVP)

### F1: Notification Monitoring and Parsing
- Monitor notifications using `NotificationListenerService`.
- Filter for Google Maps navigation notifications during public transport mode.
- Extract: current stop name, next stop name, remaining stops count, ETA to destination, route line identifier, and navigation status (active/inactive).
- Handle notification updates (same notification ID, updated text) and new notification creation/ dismissal.

### F2: Wear OS Watch Display
- Show current stop, next stop, remaining stops, and ETA on the watch face during active navigation.
- Display a simple status indicator (e.g., "Navigating" with a transit icon).
- Update the display in real time as notification data changes.
- Clear the display when navigation ends (notification dismissed or replaced).

### F3: Vibration Alert
- Vibrate the watch when remaining stops reach a configurable threshold (default: 2 stops).
- Vibrate again when the next stop is the user's destination stop.
- Use a distinct vibration pattern for each alert type (approaching vs. at destination).
- Allow the user to disable alerts or adjust the threshold in phone settings.

### F4: Phone Settings Interface
- Display current service status (running, stopped, permission granted, permission denied).
- Show the last received notification data for debugging.
- Configure vibration alert threshold (1, 2, 3, or disabled).
- Toggle the foreground service on/off.
- Provide a link to the system Notification Listener settings page.

### F5: Foreground Service
- Run a foreground service on the phone to keep NLSS active and responsive.
- Display a persistent notification explaining the service purpose ("Monitoring transit navigation").
- Handle service restart after device reboot (via `RECEIVE_BOOT_COMPLETED` broadcast).

## 7. Nice-to-Have Features

1. **Haptic pattern customization** — Allow users to choose between single tap, double tap, or continuous vibration patterns.
2. **Multi-route support** — Track multiple active Google Maps navigation sessions.
3. **Stop name localization** — Display stop names in the device's preferred language.
4. **Trip summary** — Show a brief summary of the completed trip after navigation ends.
5. **Do Not Disturb integration** — Respect system DND mode and suppress alerts when active.
6. **Quick action button** — Add a "I'm off" button on the watch to manually dismiss navigation tracking early.

## 8. Technology Stack

### Phone App
| Component | Technology | Version |
|-----------|-----------|---------|
| Language | Kotlin | 2.1+ |
| UI Framework | Jetpack Compose | Compose BOM 2025.x |
| Architecture | MVVM (Model-View-ViewModel) | — |
| Notification Access | `NotificationListenerService` | API 18+ |
| Foreground Service | `FOREGROUND_SERVICE_CONNECTED_DEVICE` | API 34+ |
| Inter-Process Communication | Wearable Data Layer (Data Item + Message API) | Wearable 20+ |
| Dependency Injection | Hilt | 2.52+ |
| Asynchronous Operations | Kotlin Coroutines + Flow | 1.7+ |
| Local Storage | DataStore (Preferences) | 1.1+ |
| Vibration | `VibrationEffect` API | API 26+ |

### Wear OS App
| Component | Technology | Version |
|-----------|-----------|---------|
| Language | Kotlin | 2.1+ |
| UI Framework | Compose for Wear OS | 1.5+ |
| Architecture | MVVM | — |
| Phone-Watch Communication | Wearable Data Layer (Data Item + Message API) | Wearable 20+ |
| Haptic Feedback | `HapticFeedback` (Compose Wear) | — |
| Dependency Injection | Hilt | 2.52+ |
| Asynchronous Operations | Kotlin Coroutines + Flow | 1.7+ |

### Shared / Build
| Component | Technology | Version |
|-----------|-----------|---------|
| Build System | Gradle (Kotlin DSL) | 8.7+ |
| Kotlin Version | 2.1+ | — |
| Android Gradle Plugin | 8.7+ | — |
| Minimum SDK | API 33 (Phone) / API 34 (Wear) | — |
| Target SDK | API 36 | — |
| Material Design | Material 3 (Compose) | latest stable |

### Dependencies (Phone App)
```gradle
// Compose BOM (manages all Compose versions)
implementation(platform("androidx.compose:compose-bom:2025.01.00")) // latest stable
implementation("androidx.compose.ui:ui")
implementation("androidx.compose.ui:ui-tooling-preview")
implementation("androidx.compose.material3:material3")

// Hilt
implementation("com.google.dagger:hilt-android:2.52")
kapt("com.google.dagger:hilt-compiler:2.52")

// DataStore
implementation("androidx.datastore:datastore-preferences:1.1.1")

// Coroutines
implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.9.0")

// Lifecycle + ViewModel
implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7") // latest stable
implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")

// Wearable Data Layer (phone side)
implementation("androidx.wear.wearable:wearable:2.0.0") // latest stable
```

### Dependencies (Wear OS App)
```gradle
// Compose for Wear OS
implementation("androidx.wear.compose:compose-material:1.5.0") // latest stable
implementation("androidx.wear.compose:compose-foundation:1.5.0")
implementation("androidx.wear.compose:compose-navigation:1.5.0")

// Wearable Data Layer (wear side)
implementation("androidx.wear.wearable:wearable:2.0.0") // latest stable

// Hilt
implementation("com.google.dagger:hilt-android:2.52")
kapt("com.google.dagger:hilt-compiler:2.52")

// Coroutines
implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.9.0")

// Serialization (for TransitData JSON)
implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.1") // latest stable
```

## 9. Architecture Overview

### High-Level Architecture

```
┌─────────────────────────────────────────────────────────────────┐
│                        PHONE APP                                 │
│  ┌──────────────────┐  ┌──────────────────┐  ┌──────────────┐  │
│  │ Notification     │  │ TransitData      │  │ Phone        │  │
│  │ Listener Service │─▶│ Parser           │─▶│ Settings     │  │
│  │ (NLSS)           │  │ (Regex/Token)    │  │ UI (Compose) │  │
│  └──────────────────┘  └──────────────────┘  └──────────────┘  │
│         │                      │                    │           │
│         ▼                      ▼                    ▼           │
│  ┌──────────────────────────────────────────────────────────┐  │
│  │              Wearable Data Layer Client                   │  │
│  │         (Sends TransitData to Wear OS)                    │  │
│  └──────────────────────────────────────────────────────────┘  │
│                              │                                  │
└──────────────────────────────┼──────────────────────────────────┘
                               │  Wearable Data Layer API
                               │  (Data Item + Message API)
                               ▼
┌─────────────────────────────────────────────────────────────────┐
│                       WEAR OS APP                                │
│  ┌──────────────────┐  ┌──────────────────┐  ┌──────────────┐  │
│  │ Wearable Data    │  │ TransitData      │  │ Watch        │  │
│  │ Layer Client     │─▶│ Repository         │─▶│ UI (Compose  │  │
│  │ (Receives data)  │  │ (Singleton)        │  │ for Wear OS) │  │
│  └──────────────────┘  └──────────────────┘  └──────────────┘  │
│                              │                                  │
│                              ▼                                  │
│  ┌──────────────────────────────────────────────────────────┐  │
│  │              Vibration Alert Manager                      │  │
│  │         (Triggers on threshold)                           │  │
│  └──────────────────────────────────────────────────────────┘  │
└─────────────────────────────────────────────────────────────────┘
```

### Phone App Components

| Component | Responsibility |
|-----------|---------------|
| `TransitNotificationListenerService` | Extends `NotificationListenerService`. Overrides `onListenerConnected()`, `onListenerDisconnected()`, `onNotificationPosted()`, and `onNotificationRemoved()`. Filters Google Maps notifications, extracts raw text. |
| `TransitDataParser` | Parses raw notification text into structured `TransitData` using regex patterns. Handles Android version differences. |
| `TransitDataRepository` | Holds the current `TransitData` state as a `StateFlow`. Emits updates to downstream consumers. |
| `WearDataSender` | Uses the Wearable Data Layer to send `TransitData` to the watch app via Data Items and Message API. |
| `ForegroundService` | Keeps the NLSS alive. Posts a persistent notification. Handles boot completion restart. |
| `SettingsViewModel` | Manages phone UI state: service status, alert threshold, debug info. |
| `SettingsScreen` | Jetpack Compose UI for settings and status display. |

### Wear OS App Components

| Component | Responsibility |
|-----------|---------------|
| `WearDataListenerService` | Extends `WearableDataListenerService`. Receives Data Items and Messages from the phone. |
| `TransitDataRepository` | Singleton repository that holds current `TransitData` as a `StateFlow`. Receives updates from the Data Layer listener. |
| `VibrationAlertManager` | Monitors `TransitData` from the repository. Triggers vibration when remaining stops reach the configured threshold. |
| `NavigationViewModel` | Exposes `TransitData` and UI state to the watch Compose UI. |
| `NavigationScreen` | Compose for Wear OS UI showing current stop, next stop, remaining stops, ETA, and status indicator. |

### Communication Architecture

The phone and watch communicate via the **Wearable Data Layer API** using a hybrid approach:

- **Data Items** (`DataItem`) carry the full `TransitData` payload on a path like `/transit/data`. The watch subscribes to data updates and receives the latest state.
- **Message API** (`MessageClient`) sends lightweight commands like `ALERT_THRESHOLD_REACHED` or `NAVIGATION_ENDED` from the phone to the watch for immediate haptic response.

This hybrid approach ensures both reliable state sync (Data Items) and low-latency alerts (Message API).

## 10. Data Flow and Sequence

### Sequence: Notification Received to Watch Display Updated

```
Google Maps -> NLSS -> Parser -> Repository -> Wearable Data Layer -> Watch UI

  1. Google Maps posts a navigation notification.
  2. TransitNotificationListenerService.onNotificationPosted() receives it.
  3. Service checks: is it from com.google.android.apps.maps?
     Is it a public transport navigation notification?
  4. TransitDataParser.parse(rawText) extracts structured data.
  5. TransitDataRepository.update(transitData) emits new state.
  6. WearDataSender.sendToWear(transitData) writes a Data Item.
  7. Wear OS WearableDataListenerService.onDataItemReceived() receives it.
  8. Wear TransitDataRepository.update(transitData) emits new state.
  9. NavigationViewModel observes the flow and recomposes the UI.
```

### Sequence: Vibration Alert Triggered

```
Repository -> Alert Manager -> Message API -> Watch Haptics

  1. TransitDataRepository emits new state with remainingStops = 2.
  2. VibrationAlertManager checks: remainingStops <= threshold (default 2)?
  3. If yes and not already alerted at this threshold:
     a. Send Message API message to watch: { type: "ALERT", stops: 2 }
     b. Watch receives message, triggers vibration pattern.
  4. When remainingStops drops below threshold again, repeat.
```

## 11. Notification Parsing Details

### Google Maps Notification Structure

Google Maps navigation notifications contain text in a predictable format. The app must parse the following fields:

| Field | Example | Extraction Method |
|-------|---------|-------------------|
| Current stop | "María Zambrano" | Regex: last named entity before "Next:" or "->" |
| Next stop | "Plaza de la Amistad" | Regex: text after "Next:" or "->" |
| Remaining stops | "3 stops" or "3 paradas" | Regex: `\d+\s*(stop|stops|parada|paradas)` |
| ETA | "12 min" | Regex: `\d+\s*min` |
| Route line | "C-1" or "Line 1" | Regex: `([A-Z]\d+|Line\s*\d+)` |
| Status | "Navigating" / "Arrived" | Keyword check |

### Regex Patterns (Kotlin)

```kotlin
// Extract remaining stops count
val REMAINING_STOPS_PATTERN = Regex("\b(\d+)\s*(?:stop|stops|parada|paradas)\b")

// Extract ETA in minutes
val ETA_PATTERN = Regex("\b(\d+)\s*min(?:ute)?s?\b")

// Extract route identifier
val ROUTE_PATTERN = Regex("(?:route|línea|line)\s*([A-Z0-9]+)", RegexOption.IGNORE_CASE)

// Extract stop names (between common delimiters)
val STOP_PATTERN = Regex("(?:next|siguiente|->|\u2192)\s*([\p{L}\s]+?)(?:\s*(?:stops|paradas|min|\d))")
```

### Android Version Differences

| Android Version | Notification Behavior | Parsing Impact |
|-----------------|----------------------|----------------|
| Android 8 (API 26) | Notifications require channels. Google Maps uses a dedicated navigation channel. | Must check `notification.channelId` to filter navigation notifications. |
| Android 10 (API 29) | Foreground service notification requirements tightened. | NLSS must run in a foreground service with proper notification. |
| Android 12 (API 31) | Notification history API available. | Can use `NotificationHistory` as a fallback if real-time listening misses a notification. |
| Android 13 (API 33) | Post notifications permission required. | App must request `POST_NOTIFICATIONS` permission at runtime. |
| Android 14 (API 34) | Foreground service type must be specified. | Must declare `FOREGROUND_SERVICE_CONNECTED_DEVICE` for NLSS. |
| Android 16 (API 36) | Notification content visibility restrictions may apply. | Test that NLSS can still read notification text on One UI 8. |

### Step 0: Real-Data Capture (Recommended Before Implementation)

Before writing the parser, capture actual Google Maps notification text on the target device:

1. Install the app on the Galaxy S22+ with API 36.
2. Start a public transport navigation in Google Maps.
3. Log the full `notification.text.toString()` and `notification.bigText?.toString()` for each notification received.
4. Save the captured text to a file or log for regex development.
5. Repeat for multiple routes and languages to build a robust regex set.

This step is critical because Google Maps notification text varies by region, language, and app version.

## 12. Wear OS UI/UX Design

### Screens and States

The watch app has a single screen with multiple states:

#### State 1: Idle (No Active Navigation)

```
+---------------------+
|                     |
|    Bus icon         |
|                     |
|   No Navigation     |
|                     |
|   Start navigation  |
|   in Google Maps    |
|                     |
+---------------------+
```

- Shows a transit icon and instructional text.
- No data displayed.

#### State 2: Active Navigation

```
+---------------------+
|  Bus icon Navigating|
|                     |
|  Current:           |
|  Maria Zambrano     |
|                     |
|  Next:              |
|  Plaza de la        |
|  Amistad            |
|                     |
|  >>> 3 stops - 12m  |
|                     |
+---------------------+
```

- Status header with icon and "Navigating" label.
- Current stop name (larger text).
- Next stop name (smaller text).
- Remaining stops count and ETA on a single line.
- Visual progress indicator (dots or bar).

#### State 3: Alert (Threshold Reached)

```
+---------------------+
|  ! 2 stops left!    |
|                     |
|  Current:           |
|  Maria Zambrano     |
|                     |
|  Next:              |
|  Plaza de la        |
|  Amistad            |
|                     |
|  >> 2 stops - 8m    |
|                     |
+---------------------+
```

- Warning icon and alert text in header.
- Watch vibrates with distinct pattern.
- Same layout as State 2 but with alert emphasis.

#### State 4: Destination Reached

```
+---------------------+
|  OK Arrived!        |
|                     |
|  Destination:       |
|  Plaza de la        |
|  Amistad            |
|                     |
|  Trip complete      |
|                     |
+---------------------+
```

- Confirmation icon and "Arrived" label.
- Shows destination stop name.
- Auto-clears after 5 seconds or on swipe.

### Interactions

- **Scroll**: Vertical scroll for long stop names (truncation with ellipsis).
- **Swipe down**: Dismiss the navigation display early (if "I'm off" feature is implemented).
- **Wear OS crown/button**: Not used for core navigation display (minimal interaction design).

### Design Principles

- Always-on display friendly: use dark background, minimal bright elements.
- Large, readable text: minimum 14sp for body, 18sp for stop names.
- High contrast: white text on dark background.
- Minimal animations: only for state transitions, not continuous motion.

## 13. Phone UI/UX Design

### Settings Screen

```
+---------------------------------+
|  MapsCOMS                       |
|                                 |
|  +---------------------------+  |
|  | Service Status            |  |
|  | * Running                 |  |
|  | Permission: Granted       |  |
|  +---------------------------+  |
|                                 |
|  +---------------------------+  |
|  | Alert Settings            |  |
|  | Vibration threshold: [2]  |  |
|  |   v                       |  |
|  +---------------------------+  |
|                                 |
|  +---------------------------+  |
|  | Debug Info                |  |
|  | Last data: 3 stops, 12m   |  |
|  +---------------------------+  |
|                                 |
|  [Open Notification Settings]   |
+---------------------------------+
```

### Phone UI Components

1. **Status Card**: Shows whether the service is running, notification permission status, and whether the watch is connected.
2. **Alert Settings Card**: Dropdown or segmented control for vibration threshold (1, 2, 3, Disabled).
3. **Debug Card** (optional, hidden in production): Shows the last parsed `TransitData` for troubleshooting.
4. **Permission Button**: Deep link to `ACTION_NOTIFICATION_LISTENER_SETTINGS` system settings.

### Permission Flow

1. On first launch, check if notification listener permission is granted.
2. If not granted, show a prominent screen explaining why the permission is needed.
3. Provide a button that opens the system settings page for the user to enable MapsCOMS.
4. After the user enables it, return to the app and verify the permission is now granted.
5. If the user denies or does not enable the permission, show a persistent banner blocking core features.

## 14. Communication Protocol

### Wearable Data Layer - Hybrid Design

The phone and watch communicate using both **Data Items** and the **Message API** from the Wearable Data Layer.

#### Data Item: Full Transit Data Sync

- **Path**: `/transit/data`
- **Type**: `DataItem` with binary payload
- **Payload**: JSON-serialized `TransitData` object
- **Direction**: Phone to Watch (one-way)
- **Trigger**: Every time `TransitData` changes on the phone
- **Purpose**: Reliable state synchronization. The watch always has the latest transit data.

```kotlin
// Phone side - send data item
val data = TransitData(
    currentStop = "Maria Zambrano",
    nextStop = "Plaza de la Amistad",
    remainingStops = 3,
    etaMinutes = 12,
    routeLine = "C-1",
    status = NavigationStatus.NAVIGATING
)
val json = Json.encodeToString(TransitData.serializer(), data)
val uri = Uri.parse("wear:///transit/data")
PutDataRequest(uri).apply {
    putPayload(json.toByteArray(Charsets.UTF_8))
}
dataClient.putDataItem(request)
```

```kotlin
// Watch side - receive data item
override fun onDataItem(dataItem: DataItem) {
    if (dataItem.uri.path == "/transit/data") {
        val json = String(dataItem.payload, Charsets.UTF_8)
        val transitData = Json.decodeFromString(TransitData.serializer(), json)
        transitDataRepository.update(transitData)
    }
}
```

#### Message API: Immediate Alerts

- **Path**: `/transit/alert`
- **Type**: `MessageClient` message
- **Payload**: `{"type": "ALERT", "stops": 2}` or `{"type": "NAVIGATION_ENDED"}`
- **Direction**: Phone to Watch (one-way)
- **Trigger**: When remaining stops reach the alert threshold, or when navigation ends
- **Purpose**: Low-latency delivery of time-sensitive commands for immediate haptic response

```kotlin
// Phone side - send alert message
val message = WearableMessage(
    path = "/transit/alert",
    payload = byteArrayOf(1, 2) // type=ALERT, stops=2
)
MessageClient.sendMessage(wearNode, message)
```

```kotlin
// Watch side - receive message
override fun onMessageReceived(messageEvent: MessageEvent) {
    when (messageEvent.path) {
        "/transit/alert" -> {
            val (type, stops) = parseMessage(messageEvent.payload)
            if (type == "ALERT") {
                vibrationAlertManager.triggerAlert(stops)
            }
        }
        "/transit/navigation_ended" -> {
            transitDataRepository.clear()
        }
    }
}
```

### Node Discovery

```kotlin
// Both phone and watch discover paired nodes
Wearable.getNodeClient(context).apply {
    getConnectedNodes().addOnSuccessListener { nodes ->
        nodes.forEach { node ->
            // Send data to each connected node
        }
    }
}
```

### Debouncing

To prevent excessive data transmission when notifications update rapidly, the phone app must debounce data sends:

```kotlin
private val debounceDelay = 2000L // 2 seconds

fun sendToWear(transitData: TransitData) {
    lastSendTime?.let { lastSend ->
        if (System.currentTimeMillis() - lastSend < debounceDelay) {
            return // Skip send, too soon
        }
    }
    lastSendTime = System.currentTimeMillis()
    // Proceed with Data Item send
}
```

## 15. Permissions and Privacy Considerations

### Required Permissions (AndroidManifest.xml)

```xml
<!-- Notification Listener Service -->
<!-- No uses-permission needed: NLSS is enabled via system settings by the user -->

<!-- Foreground Service -->
<uses-permission android:name="android.permission.FOREGROUND_SERVICE" />
<uses-permission android:name="android.permission.FOREGROUND_SERVICE_CONNECTED_DEVICE" />

<!-- Boot completion for service restart -->
<uses-permission android:name="android.permission.RECEIVE_BOOT_COMPLETED" />

<!-- Post notifications (Android 13+) -->
<uses-permission android:name="android.permission.POST_NOTIFICATIONS" />

<!-- Wearable Data Layer -->
<!-- No special permissions required for Data Layer communication -->

<!-- Vibration -->
<uses-permission android:name="android.permission.VIBRATE" />
```

### Notification Listener Permission

The `BIND_NOTIFICATION_LISTENER_SERVICE` permission is **not** declared in the manifest. Instead, the user must manually enable MapsCOMS in the system settings:

```
Settings -> Security & Privacy -> Notification Access -> MapsCOMS -> Enable
```

The app should guide the user through this flow with an in-app permission request screen.

### Privacy Considerations

1. **Data minimization**: The app only reads notification text from Google Maps. It does not read notifications from other apps.
2. **No data storage**: Transit data is not stored on the phone or watch beyond the current session. It is not uploaded to any server.
3. **No network access**: The app does not require internet access. All data flows locally between phone and watch.
4. **Transparency**: The foreground service notification clearly states what the app is doing.
5. **User control**: The user can disable the service at any time from the phone settings or system notification shade.

## 16. Battery and Performance Considerations

### Foreground Service Battery Impact

Running a foreground service has a measurable battery cost. Mitigation strategies:

1. **Service lifecycle awareness**: Stop the NLSS and foreground service when no Google Maps navigation notification is detected for a configurable period (e.g., 30 minutes). Restart when a new navigation notification appears.
2. **Debounced data sending**: As described in Section 14, debounce Wearable Data Layer sends to avoid excessive Bluetooth traffic.
3. **Efficient parsing**: Cache compiled regex patterns. Avoid creating new regex objects on every notification.
4. **Flow collection management**: Collect `StateFlow` subscriptions only when the UI is visible. Use `lifecycleScope` and `repeatOnLifecycle` to avoid collecting when the screen is off.

### Samsung-Specific Battery Optimization

Samsung devices include aggressive battery optimization (Adaptive Battery, App Power Monitor). On the Galaxy S22+:

1. **Add to unrestricted apps**: Guide users to add MapsCOMS to the unrestricted apps list:
   ```
   Settings -> Battery -> Background usage limits -> Unrestricted apps -> MapsCOMS
   ```
2. **Disable deep sleeping**: Ensure MapsCOMS is not placed in the deep sleeping apps list:
   ```
   Settings -> Battery -> App power management -> Deep sleeping apps -> Remove MapsCOMS
   ```
3. **Allow auto-start**: On some Samsung devices, apps are blocked from starting after boot. Ensure the app is allowed:
   ```
   Settings -> Apps -> MapsCOMS -> Advanced -> Auto run -> Enable
   ```
4. **Optimize for screen off**: In Developer Options, ensure that background services are not restricted when the screen is off.

### Wear OS Battery Impact

The watch app has minimal battery impact since it only receives data and displays it. However:

1. **Screen wake**: Ensure the watch screen does not wake unnecessarily. Only update the display when data actually changes.
2. **Vibration**: Use `VibrationEffect.createPredefined(EFFECT_TICK)` for short, low-energy haptics rather than long continuous vibration.

## 17. Testing Strategy

### Unit Tests

| Component | Test Focus | Framework |
|-----------|-----------|----------|
| `TransitDataParser` | Regex matching against sample notification texts. Edge cases: missing fields, unusual formats, empty strings. | JUnit 5 + Kotlin Test |
| `VibrationAlertManager` | Threshold logic: correct alert at threshold, no duplicate alerts, correct reset on navigation end. | JUnit 5 |
| `TransitDataRepository` | State emission: correct updates, flow subscription, clear behavior. | JUnit 5 + Turbine |
| `WearDataSender` | Debounce logic: correct timing, skip behavior within debounce window. | JUnit 5 |

### Integration Tests

| Component | Test Focus | Framework |
|-----------|-----------|----------|
| NLSS + Parser | End-to-end parsing of real notification text captured from the target device. | Android Instrumented Tests |
| Data Layer Communication | Phone-to-watch data sync in a simulated environment (mock nodes). | Android Instrumented Tests |
| Foreground Service | Service lifecycle: start, stop, restart on boot, notification display. | Android Instrumented Tests |

### On-Device Testing

| Scenario | Device | Notes |
|----------|--------|-------|
| Public transport navigation (bus) | Galaxy S22+ + Watch7 | Real-world test with actual Google Maps navigation |
| Public transport navigation (train/metro) | Galaxy S22+ + Watch7 | Test different transit modes |
| Multiple routes | Galaxy S22+ + Watch7 | Switch between different transit routes |
| Notification history gap | Galaxy S22+ | Simulate missed notifications (app backgrounded) |
| Battery drain test | Galaxy S22+ | Run navigation for 1+ hour, measure battery impact |
| Reboot recovery | Galaxy S22+ + Watch7 | Reboot phone, verify service restarts and reconnects |
| Permission denial | Galaxy S22+ | Test behavior when NLSS permission is revoked |
| Watch disconnection | Galaxy S22+ + Watch7 | Disconnect watch mid-navigation, reconnect, verify data sync |

## 18. Potential Risks and Mitigations

| Risk | Likelihood | Impact | Mitigation |
|------|-----------|--------|------------|
| Google Maps changes notification format | High | High | Capture real notification text early (Step 0). Build regex to be tolerant of format changes. Add debug UI to log raw notification text. |
| Notification not delivered to NLSS (Android 10+) | Medium | High | Run NLSS in a foreground service with proper type. Test on all target Android versions. |
| Battery drain from foreground service | Medium | Medium | Implement service idle detection. Guide users to battery optimization settings. Debounce data sends. |
| Wearable Data Layer connection drops | Medium | Medium | Implement reconnection logic. Queue data items if connection is lost. Show connection status in UI. |
| Notification permission not granted by user | Low | High | Clear in-app permission flow. System settings deep link. Graceful degradation with informative UI. |
| Samsung battery optimization kills service | High | High | Provide step-by-step guide for Samsung battery settings. Test on actual S22+ device. |
| Google Maps notification risk note | Medium | High | Google Maps may restrict notification content visibility in future Android versions. Monitor Google Maps update notes. Consider fallback to notification history API (Android 12+) if real-time reading becomes unreliable. |
| Parsing fails for non-English locales | Medium | Medium | Build regex patterns that handle multiple languages (English, Spanish, etc.). Capture real data in target languages during Step 0. |

## 19. Development Roadmap / Milestones

### Phase 1: Foundation (Weeks 1-2)
- [ ] Set up multi-module Gradle project (phone, wear, shared)
- [ ] Configure Hilt, Coroutines, DataStore in both modules
- [ ] Implement `TransitNotificationListenerService` skeleton
- [ ] Implement basic notification filtering (Google Maps package name)
- [ ] Set up Wearable Data Layer client on both phone and watch

### Phase 2: Parsing and Data Model (Weeks 3-4)
- [ ] Capture real Google Maps notification text on Galaxy S22+ (Step 0)
- [ ] Develop and refine `TransitDataParser` regex patterns
- [ ] Define `TransitData` data class with serialization
- [ ] Write unit tests for parser against captured samples
- [ ] Implement `TransitDataRepository` on both phone and watch

### Phase 3: Watch UI (Weeks 5-6)
- [ ] Implement watch Compose for Wear OS navigation screen
- [ ] Connect watch UI to `TransitDataRepository` via ViewModel
- [ ] Implement all four watch states (Idle, Active, Alert, Arrived)
- [ ] Implement `VibrationAlertManager` with configurable threshold
- [ ] On-device testing on Galaxy Watch7

### Phase 4: Phone UI and Integration (Weeks 7-8)
- [ ] Implement phone Jetpack Compose settings screen
- [ ] Implement foreground service with proper notification
- [ ] Wire phone `TransitDataRepository` to Wearable Data Layer sender
- [ ] Implement debounced data sending
- [ ] End-to-end testing: notification -> parse -> send -> watch display

### Phase 5: Hardening and Polish (Weeks 9-10)
- [ ] Battery optimization testing on Galaxy S22+
- [ ] Samsung-specific battery settings guide implementation
- [ ] Edge case handling: missing fields, unusual formats, rapid updates
- [ ] Permission flow polish and error handling
- [ ] Connection drop handling and reconnection logic

### Phase 6: Testing and Release Prep (Weeks 11-12)
- [ ] Comprehensive on-device testing (all scenarios from Section 17)
- [ ] Performance profiling: battery drain, memory, CPU
- [ ] Bug fixes from testing
- [ ] Documentation and user guide
- [ ] Prepare release build and internal testing track

## 20. Open Questions

1. **Google Maps notification format stability**: Has Google Maps changed its public transport notification format recently? Is there a changelog or community tracking this?
2. **Notification history API fallback**: If real-time NLSS reading fails on Android 16, can the `NotificationHistory` API (API 31+) reliably recover missed navigation data?
3. **Wear OS always-on display**: Should the watch display update the always-on display, or only when the watch face is active? This affects battery and visibility.
4. **Multi-instance notifications**: Does Google Maps post one persistent notification that updates, or multiple notifications? This affects how we track state.
5. **Vibration pattern standards**: What vibration patterns are standard on Wear OS for alerts? Should we use predefined `VibrationEffect` patterns or custom ones?
6. **Watch crown interaction**: Can the Wear OS crown be used to dismiss navigation early? This requires checking the Compose for Wear OS gesture API.
7. **Google Play Services availability**: Is the Wearable Data Layer available on all Wear OS devices, or only those with Google Play Services? What about non-Google Wear OS devices?
8. **Notification channel IDs**: What is the exact notification channel ID used by Google Maps for navigation? This is needed for reliable filtering on Android 8+.
9. **Cross-version testing**: Should we test on devices running Android 13-15 as well, or only on the target Android 16 device?
10. **App distribution**: Will this app be published on Google Play, or distributed internally? This affects signing, testing tracks, and permission requirements.

<!-- TODO: fix in implementation --> 

WearableDataListenerService does not exist → the correct class is WearableListenerService.

MessageClient.sendMessage(wearNode, message) → the actual signature is sendMessage(nodeId: String, path: String, data: ByteArray). WearableMessage does not exist.

PutDataRequest with wear:///transit/data → the URI is constructed using PutDataRequest.create(“/transit/data”), not Uri.parse(“wear:///...”).

The debounce is not a Flow.debounce() → the example is a simple if (time - last < 2000) return. This causes the last event—which is usually the most important one (the current stop)—to be lost. You must use Flow.debounce() or sample().

The threshold alert must NOT be debounced → the document mentions this, but the code does not follow it. If the update that crosses the threshold falls within the debounce window, the critical vibration is lost.

Translated with DeepL.com (free version)
