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
4. Operate reliably across Android 13 (One UI 5.1 on Galaxy S22+) and Wear OS 5 (One UI 8 Watch on Galaxy Watch7).
5. Require no third-party transit APIs or manual route input — the app passively reads Google Maps navigation state.

### Non-Goals

1. Building a full transit navigation app from scratch. The app does not plan routes or search for destinations.
2. Supporting transit apps other than Google Maps.
3. Providing turn-by-turn walking directions at the destination.
4. Supporting devices older than Android 13 or Wear OS 5.
5. Offering offline route caching or trip history storage.

## 4. Target Devices and OS Versions

| Device | Model | OS Version | Android API Level |
|--------|-------|------------|-------------------|
| Phone | Samsung Galaxy S22+ | One UI 5.1 (Android 13) | API 33 |
| Watch | Samsung Galaxy Watch7 | One UI 8 Watch (Wear OS 5) | API 34 |

**Minimum supported versions:** Android 13 (API 33) for the phone app, Wear OS 5 (API 34) for the watch app.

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
| Language | Kotlin | 2.0+ |
| UI Framework | Jetpack Compose | 1.6+ |
| Architecture | MVVM (Model-View-ViewModel) | — |
| Notification Access | `NotificationListenerService` | API 18+ |
| Foreground Service | `ForegroundServiceType.notification` | API 34+ |
| Inter-Process Communication | Wearable Data Layer Message API | Wearable 20+ |
| Dependency Injection | Hilt | 2.51+ |
| Asynchronous Operations | Kotlin Coroutines + Flow | 1.7+ |
| Local Storage | DataStore (Preferences) | 1.1+ |
| Vibration | `VibrationEffect` API | API 26+ |

### Wear OS App
| Component | Technology | Version |
|-----------|-----------|---------|
| Language | Kotlin | 2.0+ |
| UI Framework | Compose for Wear OS | 1.0+ |
| Architecture | MVVM | — |
| Phone-Watch Communication | Wearable Data Layer Message API | Wearable 20+ |
| Haptic Feedback | `HapticFeedback` (Compose Wear) | — |
| Dependency Injection | Hilt | 2.51+ |
| Asynchronous Operations | Kotlin Coroutines + Flow | 1.7+ |

### Shared / Build
| Component | Technology | Version |
|-----------|-----------|---------|
| Build System | Gradle (Kotlin DSL) | 8.5+ |
| Kotlin Version | 2.0.20+ | — |
| Android Gradle Plugin | 8.2+ | — |
| Minimum SDK | API 33 (Phone) / API 34 (Wear) | — |
| Target SDK | API 34 | — |
| Material Design | Material 3 (Compose) | 1.2+ |

### Dependencies (Phone App)
```gradle
// Hilt
implementation("com.google.dagger:hilt-android:2.51.1")
kapt("com.google.dagger:hilt-compiler:2.51.1")

// DataStore
implementation("androidx.datastore:datastore-preferences:1.1.1")

// Coroutines
implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.7.3")
implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.7.3")

// Lifecycle + ViewModel
implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.7.0")
implementation("androidx.lifecycle:lifecycle-runtime-compose:2.7.0")

// Wearable Data Layer (phone side)
implementation("androidx.wear:wear:1.3.0")
implementation("androidx.wear.wearable:wearable:2.0.0")
```

### Dependencies (Wear OS App)
```gradle
// Compose for Wear OS
implementation("androidx.wear.compose:compose-material:1.3.1")
implementation("androidx.wear.compose:compose-foundation:1.3.1")
implementation("androidx.wear.compose:compose-navigation:1.3.1")

// Wearable Data Layer (wear side)
implementation("androidx.wear.wearable:wearable:2.0.0")

// Hilt
implementation("com.google.dagger:hilt-android:2.51.1")
kapt("com.google.dagger:hilt-compiler:2.51.1")

// Coroutines
implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.7.3")
implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.7.3")
```

## 9. Architecture Overview

### High-Level Component Diagram

```
+----------------------------------------------------------+
|                     PHONE APP                             |
|  +----------------------------------------------------+  |
|  |           Foreground Service (NLSS)                 |  |
|  |  +---------------+  +--------------+  +---------+  |  |
|  |  | Notification  |  |  Parser      |  | Local   |  |  |
|  |  | Listener      |--|  & Filter    |--| Broadcast|  |  |
|  |  | Service       |  |              |  | Sender  |  |  |
|  |  +---------------+  +--------------+  +---------+  |  |
|  +----------------------------------------------------+  |
|  +----------------------------------------------------+  |
|  |           Phone UI (Compose)                        |  |
|  |  +---------------+  +--------------+  +---------+  |  |
|  |  | Settings      |  |  Status      |  | Debug   |  |  |
|  |  | Screen        |  |  Screen      |  | Panel   |  |  |
|  |  +---------------+  +--------------+  +---------+  |  |
|  +----------------------------------------------------+  |
+-----------------------------|------------------------------+
                              | Wearable Data Layer Message API
                              +------------------------------+
+----------------------------------------------------------+
|                    WEAR OS APP                            |
|  +----------------------------------------------------+  |
|  |           Wear UI (Compose for Wear OS)             |  |
|  |  +---------------+  +--------------+  +---------+  |  |
|  |  | Navigation    |  | Alert        |  | Idle    |  |  |
|  |  | Screen        |  | Manager      |  | Screen  |  |  |
|  |  +---------------+  +--------------+  +---------+  |  |
|  +----------------------------------------------------+  |
|  +----------------------------------------------------+  |
|  |           Data Layer Listener                       |  |
|  |  +---------------+  +--------------+                |  |
|  |  | Message       |  | State Update |                |  |
|  |  | Listener      |--| Flow         |                |  |
|  |  +---------------+  +--------------+                |  |
|  +----------------------------------------------------+  |
+----------------------------------------------------------+
```

### Phone App Components

| Component | Responsibility |
|-----------|---------------|
| `TransitNotificationListenerService` | Extends `NotificationListenerService`. Receives `onNotificationPosted` and `onNotificationRemoved` callbacks. Filters for Google Maps notifications. |
| `MapsNotificationParser` | Parses notification `CharSequence` text and `Bundle` extras to extract structured transit data. Stateless utility class. |
| `TransitDataRepository` | Holds the current transit state as a `StateFlow<TransitData>`. Updated by the parser. Exposed to UI via ViewModel. |
| `TransitForegroundService` | Runs as a foreground service. Binds to the NLSS. Sends transit data to the watch via the Wearable Data Layer Message API. |
| `SettingsViewModel` / `SettingsScreen` | Displays service status, alert threshold, and configuration options. Uses DataStore for persistent settings. |
| `StatusViewModel` / `StatusScreen` | Displays current navigation state and last received data. |

### Wear OS App Components

| Component | Responsibility |
|-----------|---------------|
| `WearableMessageListener` | Extends `WearableListenerService`. Receives messages from the phone app via the Data Layer Message API. |
| `TransitDataFlow` | Exposes incoming transit data as a `StateFlow<TransitData?>` for the UI. |
| `AlertManager` | Monitors remaining stops count. Triggers vibration when the threshold is reached. Uses `VibrationEffect` API. |
| `NavigationScreen` | Main watch screen. Displays current stop, next stop, remaining stops, and ETA. Uses Compose for Wear OS lazy lists and cards. |
| `IdleScreen` | Default screen when no navigation is active. Shows a simple "No active navigation" message. |

### Communication Choice

**Decision:** Use the Wearable Data Layer Message API for phone-to-watch communication.

**Rationale:**
- The Message API is designed for low-latency, small-payload communication between phone and watch.
- It works reliably even when the watch screen is off (message is queued and delivered when the watch is reachable).
- The Data Layer API is the standard approach for Wear OS communication and is well-documented.
- The Data Item API could complement the Message API for settings synchronization (persistent state sync).

## 10. Data Flow and Sequence

### Sequence: Navigation Starts

```
1. User starts public transport navigation in Google Maps
2. Google Maps posts a notification (e.g., "Head north on Road A for 300 m")
3. TransitNotificationListenerService.onNotificationPosted() is called
4. Service checks: notification.packageName == "com.google.android.apps.maps"
5. Service checks: notification text contains transit indicators (stop names, "Alight at", etc.)
6. MapsNotificationParser.parse(notification) extracts TransitData
7. TransitDataRepository.update(transitData) emits new value
8. TransitForegroundService sends TransitData to watch via Wearable Data Layer Message API
9. WearableMessageListener.onMessageReceived() receives the message
10. TransitDataFlow.update() emits new value to watch UI
11. NavigationScreen recomposes with updated data
12. AlertManager checks remainingStops against threshold
13. If threshold reached, AlertManager triggers watch vibration
```

### Sequence: Navigation Ends

```
1. User arrives at destination or cancels navigation in Google Maps
2. Google Maps dismisses or replaces the navigation notification
3. TransitNotificationListenerService.onNotificationRemoved() is called
4. Service identifies the notification as a Google Maps transit notification
5. TransitDataRepository.update(null) emits null (navigation ended)
6. TransitForegroundService sends a "navigation ended" message to the watch
7. WearableMessageListener receives the message
8. TransitDataFlow.update(null) emits null
9. NavigationScreen transitions to IdleScreen
```

### Data Model

```kotlin
data class TransitData(
    val routeLine: String?,           // e.g., "Line 42", "Bus 123", "Metrò L3"
    val currentStop: String?,         // e.g., "Plaça de Catalunya"
    val nextStop: String?,            // e.g., "Urquinaona"
    val destinationStop: String?,     // e.g., "Sagrada Família"
    val remainingStops: Int,          // e.g., 3
    val etaMinutes: Int?,             // e.g., 12 (null if unavailable)
    val isAlightWarning: Boolean,     // true if Google Maps is showing "Alight at X"
    val timestamp: Long               // System.currentTimeMillis() when parsed
)

data class AppSettings(
    val alertThreshold: Int = 2,      // Vibrate when remainingStops <= this
    val alertEnabled: Boolean = true,
    val lastTransitData: TransitData? = null
)
```

### Wearable Data Layer Constants

```kotlin
object WearableKeys {
    const val PATH_TRANSIT_DATA = "/transit_data"
    const val PATH_SETTINGS = "/settings"
    const val MESSAGE_TYPE_NAVIGATION_START = "NAV_START"
    const val MESSAGE_TYPE_NAVIGATION_UPDATE = "NAV_UPDATE"
    const val MESSAGE_TYPE_NAVIGATION_END = "NAV_END"
    const val EXTRA_TRANSIT_DATA = "transit_data"
}
```

## 11. Notification Parsing Details

### Google Maps Notification Structure

Google Maps navigation notifications follow a general pattern. During public transport navigation, the notification text includes:

1. **Turn-by-turn instruction** — e.g., "Head north on Carrer de Provença for 300 m"
2. **Transit line info** — e.g., "Take Line 4 towards Sagrada Família"
3. **Stop information** — e.g., "Next stop: Urquinaona", "3 stops remaining"
4. **ETA** — e.g., "Arrive at 14:30"
5. **Alight warning** — e.g., "Alight at Sagrada Família"

### Parsing Strategy

```kotlin
fun parseMapsNotification(notification: Notification): TransitData? {
    val text = notification.extras.getCharSequence(Notification.EXTRA_TITLE)
        ?: notification.extras.getCharSequence(Notification.EXTRA_TEXT)
        ?: notification.extras.getCharSequence(Notification.EXTRA_SUBTEXT)
        ?: return null

    val textString = text.toString()

    // Check if this is a public transport notification
    if (!isPublicTransportNotification(textString)) return null

    val routeLine = extractRouteLine(textString)
    val currentStop = extractCurrentStop(textString)
    val nextStop = extractNextStop(textString)
    val destinationStop = extractDestinationStop(textString)
    val remainingStops = extractRemainingStops(textString)
    val etaMinutes = extractETA(textString)
    val isAlightWarning = textString.containsRegex("(?i)(alight|bajar|descender)")

    return TransitData(
        routeLine = routeLine,
        currentStop = currentStop,
        nextStop = nextStop,
        destinationStop = destinationStop,
        remainingStops = remainingStops,
        etaMinutes = etaMinutes,
        isAlightWarning = isAlightWarning,
        timestamp = System.currentTimeMillis()
    )
}
```

### Extraction Helpers (Pseudo-code)

```kotlin
fun extractRouteLine(text: String): String? {
    // Match patterns like "Line 42", "Bus 123", "Metrò L3", "T4"
    val pattern = Regex("(?:Line|Bus|Metrò|Metro|Tram|T)\\s*\\d+[A-Z]?")
    return pattern.find(text)?.value
}

fun extractNextStop(text: String): String? {
    // Match patterns like "Next stop: X", "Próxima parada: X"
    val pattern = Regex("(?i)(?:next\\s+stop|próxima\\s+parada|próxima parada|next station):\\s*(.+?)(?:,|\\.|$)")
    return pattern.find(text)?.groupValues?.get(1)?.trim()
}

fun extractRemainingStops(text: String): Int {
    // Match patterns like "3 stops remaining", "2 paradas más"
    val pattern = Regex("(\\d+)\\s+(?:stops?|paradas?|stations?|estaciones?)")
    val match = pattern.find(text)
    return match?.groupValues?.get(1)?.toIntOrNull() ?: -1
}

fun extractETA(text: String): Int? {
    // Match patterns like "Arrive at 14:30", "12 min"
    val pattern = Regex("(\\d+)\\s+min")
    val match = pattern.find(text)
    return match?.groupValues?.get(1)?.toIntOrNull()
}
```

### Android Version Differences

| Android Version | Notification Access Behavior | Impact |
|----------------|-----------------------------|--------|
| Android 8 (API 26) | Notifications are grouped. NLSS receives grouped notification updates. | Must handle `Notification.Group` and extract individual notification content. |
| Android 10 (API 29) | `Notification.EXTRA_TITLE` and `EXTRA_TEXT` may be null for privacy. Content is in `bigText` or `style`. | Use `notification.style` to extract expanded text. Check `BigTextStyle` and `InboxStyle`. |
| Android 13 (API 33) | NLSS requires `BIND_NOTIFICATION_LISTENER_SERVICE` permission. Foreground service requires `FOREGROUND_SERVICE_TYPE_SPECIAL_USE` or `FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE`. | Declare correct `foregroundServiceType` in manifest. |
| Android 14 (API 34) | Foreground service notification requirements are stricter. Service must start within 5 seconds of being started. | Ensure NLSS binds quickly. Use `startForegroundService()` followed by `startForeground()` promptly. |

### Resilience Strategy

1. **Multiple text sources** — Check `EXTRA_TITLE`, `EXTRA_TEXT`, `EXTRA_SUBTEXT`, `style.bigText`, and `style.text` in order.
2. **Fallback parsing** — If structured extraction fails, fall back to keyword matching for key terms (stop names, numbers).
3. **Stale data detection** — Include a timestamp in parsed data. If data is older than 60 seconds, treat it as stale and request a refresh.
4. **Format versioning** — Store the last known notification format. If parsing consistently fails, log the raw notification text for debugging and notify the user.

## 12. Wear OS UI/UX Design

### Screens and States

The watch app has two primary screens managed by Compose Navigation:

#### Screen 1: IdleScreen (Default)

```
+--------------------------+
|  [Transit Icon]          |
|                          |
|    No active navigation  |
|                          |
|  Start navigation in     |
|  Google Maps to begin    |
|                          |
+--------------------------+
```

- Shown when no transit data is received or navigation has ended.
- Simple centered text with a transit icon.
- Auto-transitions to NavigationScreen when data arrives.

#### Screen 2: NavigationScreen (Active)

```
+--------------------------+
|  Line 42  🚇             |  <- Route line header
|                          |
|  Current:                |
|  Plaça Catalunya         |
|                          |
|  Next:                   |
|  Urquinaona              |
|                          |
|  3 stops remaining       |  <- Highlighted if <= threshold
|  ETA: 12 min             |
|                          |
|  [Progress Bar] ===--    |  <- Visual progress indicator
+--------------------------+
```

**Layout details:**
- Use `WatchScaffold` with a `WatchBoxWithState` for scrollable content.
- Route line at the top in a larger font (24sp).
- Current stop and next stop in medium font (18sp).
- Remaining stops and ETA in smaller font (14sp).
- Progress bar shows visual progress through the route (filled portion = stops passed).
- When `isAlightWarning` is true, the next stop text pulses or changes color.

### Compose for Wear OS Screen Implementation (Pseudo-code)

```kotlin
@Composable
fun NavigationScreen(
    transitData: TransitData?,
    modifier: Modifier = Modifier
) {
    WatchScaffold(
        modifier = modifier
    ) { padding ->
        if (transitData == null) {
            IdleScreen(modifier = Modifier.padding(padding))
        } else {
            Column(
                modifier = Modifier
                    .padding(padding)
                    .fillMaxSize()
                    .verticalScroll(WearLocalScrollbarState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                // Route line
                Text(
                    text = transitData.routeLine ?: "Transit",
                    style = MaterialTheme.typography.displaySmall,
                    modifier = Modifier.padding(bottom = 16.dp)
                )

                // Current stop
                Text(
                    text = "Current:",
                    style = MaterialTheme.typography.labelMedium
                )
                Text(
                    text = transitData.currentStop ?: "—",
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(bottom = 8.dp)
                )

                // Next stop
                Text(
                    text = "Next:",
                    style = MaterialTheme.typography.labelMedium
                )
                Text(
                    text = transitData.nextStop ?: "—",
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(bottom = 8.dp)
                )

                // Remaining stops + ETA
                Row {
                    Text(
                        text = "${transitData.remainingStops} stops remaining",
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (transitData.remainingStops <= 2) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        }
                    )
                    Text(
                        text = "  •  ETA: ${transitData.etaMinutes} min",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }

                // Progress bar
                LinearProgressIndicator(
                    progress = calculateProgress(transitData),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 16.dp)
                )
            }
        }
    }
}
```

### Interactions

- **Scroll** — If content exceeds screen height, the user can rotate the crown or swipe to scroll.
- **Tap** — No tap actions in MVP. Future: tap to dismiss alerts or mark "I'm off."
- **Watch face** — The app does not integrate with the watch face. It uses its own full-screen UI during navigation.

### Alert Visual Feedback

When the vibration alert triggers, the watch screen briefly highlights the remaining stops text (e.g., flashes red) in addition to the haptic feedback. This provides dual sensory confirmation.

## 13. Phone UI/UX Design

### Screens

#### Screen 1: Status Screen (Default)

Displays the current state of the monitoring service:

```
+----------------------------------+
|  MapsCOMS                        |
|                                  |
|  [●] Service Running             |  <- Green dot = running
|  [✓] Permission Granted          |  <- Checkmark = granted
|                                  |
|  Last Received:                  |
|  Line 42 — 3 stops remaining     |
|  Plaça Catalunya → Urquinaona    |
|                                  |
|  [Settings Button]               |
+----------------------------------+
```

#### Screen 2: Settings Screen

```
+----------------------------------+
|  Settings               [←]      |
|                                  |
|  Alert Threshold                 |
|  [1 stop] [2 stops] [3 stops]    |
|              [Disabled]          |
|                                  |
|  Vibration Alerts                |
|  [Toggle: ON]                    |
|                                  |
|  Service                         |
|  [Toggle: Running]               |
|                                  |
|  Notification Listener           |
|  [Open System Settings →]        |
|                                  |
|  Debug Info                      |
|  [Show Last Notification]        |
+----------------------------------+
```

### Permission Flow

1. **First launch** — The app checks if `android.permission.BIND_NOTIFICATION_LISTENER_SERVICE` is granted.
2. **If not granted** — The Status Screen shows a prominent "Enable Notification Access" button.
3. **Button action** — Opens the system settings page at `Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS`.
4. **User enables** — The user manually enables MapsCOMS in the system settings. The app detects the change via `NotificationListenerService` registration callback.
5. **If still not granted** — Show an explanatory dialog about why the permission is needed (reads only Google Maps notifications during transit navigation).

### Service Status States

| State | Indicator | Meaning |
|-------|-----------|---------|
| `IDLE` | Gray dot | Service is not running. User can start it. |
| `RUNNING` | Green dot | Service is running and monitoring notifications. |
| `PERMISSION_DENIED` | Red dot | Notification listener permission is not granted. |
| `NAVIGATING` | Blue dot + transit icon | Currently receiving transit data from Google Maps. |

## 14. Communication Protocol

### Wearable Data Layer — Message API

#### Message Path and Payload

```kotlin
// Phone sends to watch
val dataItem = DataItemBuilder()
    .setPath(WearableKeys.PATH_TRANSIT_DATA)
    .putMessage(
        type = WearableKeys.MESSAGE_TYPE_NAVIGATION_UPDATE,
        payload = TransitData.toJson()  // JSON string serialization
    )
    .build()

Wearable.getDataClient(context).putDataItem(dataItem)
```

#### Message Types

| Type | Direction | Payload | Trigger |
|------|-----------|---------|---------|
| `NAV_START` | Phone → Watch | Full `TransitData` | First notification received after idle |
| `NAV_UPDATE` | Phone → Watch | Full `TransitData` | Every notification update |
| `NAV_END` | Phone → Watch | Empty | Notification removed or navigation cancelled |
| `SETTINGS_SYNC` | Phone → Watch | `AppSettings` JSON | Settings changed or watch reconnects |

#### Watch-Side Listener

```kotlin
class WearableMessageListener : WearableListenerService() {

    private val _transitData = MutableStateFlow<TransitData?>(null)
    val transitData: StateFlow<TransitData?> = _transitData.asStateFlow()

    override fun onDataItemChanged(dataItem: DataItem) {
        if (dataItem.uri.path != WearableKeys.PATH_TRANSIT_DATA) return

        val payload = dataItem.metaData.getString("payload")
            ?: return

        when (val type = dataItem.metaData.getString("type")) {
            WearableKeys.MESSAGE_TYPE_NAVIGATION_UPDATE -> {
                val transitData = TransitData.fromJson(payload)
                _transitData.value = transitData
            }
            WearableKeys.MESSAGE_TYPE_NAVIGATION_END -> {
                _transitData.value = null
            }
        }
    }

    override fun onMessageReceived(messageReq: MessageRequest) {
        // Alternative: handle Message API (lower latency for small payloads)
        if (messageReq.data.isNotEmpty()) {
            val message = MessageRequest.deserialize(messageReq.data)
            // Process message similarly to onDataItemChanged
        }
    }
}
```

### Connection Management

- The Wearable Data Layer automatically manages the phone-watch connection.
- Messages are queued if the watch is unreachable and delivered when reconnected.
- The watch app should handle stale data by checking the `timestamp` field in `TransitData`.
- If no data is received for 120 seconds, the watch app should assume navigation has ended and transition to IdleScreen.

### Alternative: Local Broadcast (Phone-Only)

If the app later adds phone-only features (e.g., a lock-screen overlay), a local `BroadcastReceiver` with `EXPORTED=false` can share data between the foreground service and the UI activity without involving the Data Layer.

## 15. Permissions and Privacy Considerations

### Required Permissions

```xml
<!-- Phone App Manifest -->
<manifest>
    <!-- Notification Listener Service -->
    <uses-permission android:name="android.permission.BIND_NOTIFICATION_LISTENER_SERVICE" />

    <!-- Foreground Service -->
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE" />
    <uses-permission android:name="android.permission.FOREGROUND_SERVICE_SPECIAL_USE" />

    <!-- Boot completion to restart service -->
    <uses-permission android:name="android.permission.RECEIVE_BOOT_COMPLETED" />

    <!-- Wearable Data Layer -->
    <uses-permission android:name="android.permission.INTERNET" />
    <uses-permission android:name="android.permission.ACCESS_NETWORK_STATE" />

    <!-- Vibration (for future phone alerts) -->
    <uses-permission android:name="android.permission.VIBRATE" />

    <application>
        <service
            android:name=".service.TransitNotificationListenerService"
            android:exported="true"
            android:label="MapsCOMS Transit Monitor"
            android:permission="android.permission.BIND_NOTIFICATION_LISTENER_SERVICE">
            <intent-filter>
                <action android:name="android.service.notification.NotificationListenerService" />
            </intent-filter>
        </service>

        <service
            android:name=".service.TransitForegroundService"
            android:foregroundServiceType="specialUse"
            android:exported="false">
            <property
                android:name="android.app.PROPERTY_SPECIAL_USE_FGS_SUBTYPE"
                android:value="Transit navigation monitoring" />
        </service>
    </application>
</manifest>
```

### Privacy Considerations

1. **Minimal data collection** — The app reads only Google Maps navigation notifications. It does not read other notifications, messages, or app data.
2. **No data storage** — Transit data is not stored on the phone or watch beyond what is necessary for real-time display. No trip history is saved.
3. **No data transmission** — Transit data is sent only to the paired watch via the local Wearable Data Layer. It is not uploaded to any server.
4. **No internet required** — The app does not require internet access. All data comes from Google Maps notifications and is sent locally to the watch.
5. **Transparency** — The foreground service notification clearly states that the app monitors Google Maps notifications for transit navigation. The settings screen explains what data is read and why.
6. **User control** — The user can disable the service at any time from the phone settings. The user can also revoke Notification Listener permission in system settings.

### Google Play Policy Compliance

- The app must declare the Notification Listener permission in the Google Play declaration form.
- The app must have a clear privacy policy stating that no personal data is collected or transmitted.
- The foreground service notification must accurately describe the service purpose.

## 16. Battery and Performance Considerations

### Foreground Service Battery Impact

A foreground service with a notification is exempt from most background execution limits. However, the service should minimize CPU wake time:

1. **Event-driven processing** — The NLSS callback is triggered only when a new notification is posted or removed. The parser runs synchronously in the callback thread and should complete in under 10 ms.
2. **Debounced watch updates** — If multiple notifications arrive in quick succession (e.g., Google Maps posts both a turn instruction and a stop update), batch them into a single watch update. Use a 500 ms debounce window.
3. **No polling** — The app does not poll for notifications or data. It reacts only to NLSS callbacks and Data Layer events.

### Battery Optimization Exceptions

On Android 12+ (API 31+), Doze mode and App Standby buckets restrict background work. The foreground service mitigates this, but the user may need to exclude the app from battery optimization for reliable operation:

1. **Request exemption** — On first start, prompt the user to exclude MapsCOMS from battery optimization via `ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`.
2. **Samsung-specific** — On Samsung devices, the "Sleeping apps" and "Deep sleeping apps" lists in Device Care may also restrict the app. Provide a link to the Samsung-specific settings in the phone UI.

### Performance Targets

| Metric | Target |
|--------|--------|
| Notification-to-watch update latency | < 2 seconds |
| Parser execution time | < 10 ms per notification |
| Watch UI recomposition time | < 16 ms (60 fps on watch) |
| Service memory footprint | < 30 MB |
| Battery impact | < 3% per hour of active navigation |

### Watch-Side Performance

- Compose for Wear OS runs on a lower-power GPU. Keep the UI tree shallow and avoid complex animations.
- Use `LazyColumn` for scrollable content to avoid measuring all items at once.
- Debounce watch UI updates to avoid excessive recomposition. Coalesce multiple incoming data updates into a single emission.

## 17. Testing Strategy

### Unit Tests

| Component | Test Focus | Framework |
|-----------|-----------|-----------|
| `MapsNotificationParser` | Parse various notification text formats (English, Spanish, Catalan). Handle missing fields. Handle malformed text. | JUnit 5 + Kotlin Test |
| `AlertManager` | Trigger vibration at correct threshold. Suppress vibration when disabled. Handle edge cases (remainingStops = 0, negative). | JUnit 5 + Kotlin Test |
| `TransitDataRepository` | Emit correct values on update. Handle null (navigation end). Thread safety with concurrent updates. | JUnit 5 + Kotlin Test |
| `WearableMessageListener` | Deserialize correct data from Data Layer messages. Handle malformed payloads. | JUnit 5 + Kotlin Test |

### Integration Tests

| Test | Focus | Method |
|------|-------|--------|
| NLSS → Parser → Repository | End-to-end data flow from notification receipt to repository update. | Instrumented test with mocked notification. |
| Repository → Watch Message | Data flows from phone repository to watch listener. | Two-device instrumented test (phone + watch emulator or physical devices). |
| Settings Persistence | Settings changes survive app restart. | Instrumented test with DataStore. |

### On-Device Tests

| Test | Focus | Method |
|------|-------|--------|
| Real Google Maps Navigation | Parse actual Google Maps notifications during a real bus/train ride. | Manual testing on Galaxy S22+ with Google Maps installed. |
| Watch Display | Verify watch UI renders correctly with real data. | Manual testing on Galaxy Watch7. |
| Vibration Alerts | Verify vibration triggers at correct threshold. | Manual testing on Galaxy Watch7. |
| Battery Impact | Measure battery drain during a 1-hour navigation session. | Use Android Studio Battery Profiler on Galaxy S22+. |
| Notification Permission Flow | Verify permission request and grant flow works correctly. | Manual testing on fresh install. |
| Boot Restart | Verify service restarts after device reboot. | Reboot Galaxy S22+ and verify service starts. |

### Test Data Examples

```kotlin
// Test case: English notification
val englishNotification = "Line 42 • Next stop: Urquinaona • 3 stops remaining • Arrive 14:30"

// Test case: Spanish notification
val spanishNotification = "Línea 42 • Próxima parada: Urquinaona • 3 paradas más • Llegada 14:30"

// Test case: Alight warning
val alightNotification = "Alight at Sagrada Família • This is your destination stop"

// Test case: Turn instruction (not transit-specific)
val turnNotification = "Head north on Carrer de Provença for 300 m"
// Expected: NOT parsed as transit data (no stop info)
```

## 18. Potential Risks and Mitigations

| Risk | Likelihood | Impact | Mitigation |
|------|-----------|--------|------------|
| Google Maps changes notification format | High | High | Implement resilient parsing with multiple text sources. Log raw notifications for debugging. Add a "format changed" detection mechanism. |
| Notification Listener permission revoked by user | Medium | Medium | Detect permission loss via NLSS callback. Show a clear UI prompt to re-enable. |
| Foreground service killed by system | Medium | High | Use `FOREGROUND_SERVICE_TYPE_SPECIAL_USE` with clear subtype. Request battery optimization exemption. Implement service restart via `RECEIVE_BOOT_COMPLETED`. |
| Samsung battery optimization restricts service | High (on Samsung) | High | Provide Samsung-specific instructions in the UI. Link to Device Care settings. Request exemption via `ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS`. |
| Watch loses connection during navigation | Medium | Low | Messages are queued by the Data Layer. When reconnected, the phone sends a full update. The watch shows stale data with a timestamp until updated. |
| Parsing produces incorrect data | Medium | Medium | Validate parsed data (e.g., remainingStops must be >= 0). If validation fails, discard the data and log the raw notification. |
| Multiple Google Maps notifications in quick succession | Low | Low | Debounce watch updates by 500 ms. Only send the latest data after the debounce window. |
| User starts navigation in a non-English Google Maps | High | Low | Parsing uses regex patterns that match stop names regardless of language. Route line extraction may fail for non-Latin scripts, but stop info should still parse. |

## 19. Development Roadmap / Milestones

### Milestone 1: Project Setup and Foundation (Week 1-2)
- Create Android project with phone and wear modules.
- Configure Gradle, Kotlin, Hilt, and Compose dependencies.
- Set up MVVM architecture skeleton for both modules.
- Implement `TransitNotificationListenerService` skeleton (no parsing).
- Implement `WearableMessageListener` skeleton (no processing).
- **Deliverable:** App builds and runs on both devices. NLSS receives callbacks. Data Layer connection works.

### Milestone 2: Notification Parsing (Week 3-4)
- Implement `MapsNotificationParser` with regex-based extraction.
- Add test cases for multiple notification formats (English, Spanish, edge cases).
- Implement `TransitDataRepository` with `StateFlow`.
- Connect NLSS → Parser → Repository pipeline.
- **Deliverable:** Parser correctly extracts `TransitData` from real Google Maps notifications during a test ride.

### Milestone 3: Watch UI (Week 5-6)
- Implement `NavigationScreen` and `IdleScreen` in Compose for Wear OS.
- Connect `TransitDataFlow` to watch UI.
- Implement progress bar and visual indicators.
- Implement `AlertManager` with vibration.
- **Deliverable:** Watch displays real-time transit data and triggers vibration alerts.

### Milestone 4: Phone UI and Settings (Week 7-8)
- Implement `StatusScreen` and `SettingsScreen` in Jetpack Compose.
- Implement DataStore-based settings persistence.
- Implement permission flow (request and guide to system settings).
- Implement foreground service with persistent notification.
- **Deliverable:** Phone app shows service status, allows settings configuration, and manages the foreground service.

### Milestone 5: Integration and Hardening (Week 9-10)
- End-to-end testing on Galaxy S22+ and Galaxy Watch7.
- Battery optimization and Doze mode testing.
- Samsung-specific battery settings integration.
- Error handling and edge case fixes.
- Performance optimization (debouncing, UI responsiveness).
- **Deliverable:** App works reliably through a complete transit journey on target devices.

### Milestone 6: Polish and Release Prep (Week 11-12)
- Add nice-to-have features (quick action button, trip summary).
- Write privacy policy and Google Play store listing.
- Final QA testing and bug fixes.
- Prepare release build and sign APK/AAB.
- **Deliverable:** Release-ready APK/AAB with documentation.

## 20. Open Questions

1. **Google Maps notification format stability** — Has Google Maps changed its notification format in recent updates? Is there a way to detect format changes programmatically?

2. **Wearable Data Layer vs. Message API** — Should we use the Data Item API (persistent) or the Message API (fire-and-forget) for transit data? The Data Item API ensures the watch always has the latest data on wake, but the Message API has lower latency. A hybrid approach (Data Item for state, Message for alerts) may be optimal.

3. **Samsung Galaxy Watch7 One UI 8 Watch compatibility** — Are there any known issues with the Wearable Data Layer on One UI 8 Watch? Samsung may have custom battery management that affects background services.

4. **Notification content on Android 14** — Does Android 14 restrict notification content access for NLSS in any new way? Are there new privacy restrictions we need to account for?

5. **Multi-instance Google Maps** — Can Google Maps run in parallel instances (e.g., work profile)? Should the app handle multiple notification sources?

6. **Watch face integration** — Would a watch face complication be valuable as a nice-to-have feature? This would require a separate `WatchFaceService` implementation.

7. **Offline mode** — If the phone loses internet during navigation, Google Maps still shows stop information in its notifications. Does the app need to handle this case differently? (Likely no — the notifications still contain the same data.)

8. **Accessibility** — Should the watch UI support TalkBack and large text settings? Compose for Wear OS has built-in accessibility support, but we should verify it works correctly with transit data.

9. **App distribution** — Will this app be published on Google Play, or distributed as a sideloaded APK? This affects the required permissions declarations and Google Play policy compliance.

10. **User onboarding** — How should we guide users through the Notification Listener permission setup, which requires leaving the app and navigating system settings? Should we provide an in-app step-by-step guide?
