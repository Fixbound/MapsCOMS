# ADR-004: Declare BLUETOOTH_CONNECT for the connectedDevice Foreground Service

**Status:** Accepted

## Context

ADR-003 chose `foregroundServiceType="connectedDevice"` for the phone foreground service (`app/src/main/AndroidManifest.xml`, `TransitForegroundService`). For `targetSdkVersion >= 34`, Android requires each `foregroundServiceType` to be backed by specific permissions. The `connectedDevice` type requires `FOREGROUND_SERVICE_CONNECTED_DEVICE` AND at least one connectivity permission from: `BLUETOOTH_ADVERTISE`, `BLUETOOTH_CONNECT`, `BLUETOOTH_SCAN`, `CHANGE_NETWORK_STATE`, `CHANGE_WIFI_STATE`, `CHANGE_WIFI_MULTICAST_STATE`, `NFC`, `TRANSMIT_IR`, `UWB_RANGING`. Without one of these, `./gradlew lint` reports a `ForegroundServicePermission` error, and the service throws `SecurityException` when it starts at runtime.

`PROJECT.md` Section D and `G0-scaffold.md` Section D did not list any connectivity permission, so the scaffold as written cannot satisfy the API 34+ rule. This ADR records the correction.

## Decision

Declare `android.permission.BLUETOOTH_CONNECT` in the phone manifest. It is the connectivity permission that matches the app's real device connection: the app is a companion to a Wear OS watch and sends data over Bluetooth (`PROJECT.md` §14, "debounce Wearable Data Layer sends to avoid excessive Bluetooth traffic").

## Consequences

- `./gradlew lint` passes the `ForegroundServicePermission` check for `connectedDevice`.
- The `connectedDevice` foreground service can start without `SecurityException` on API 34+.
- Adds one permission beyond the original Section D set, so this ADR is required by `AGENTS.md` §10.
- `BLUETOOTH_CONNECT` is a non-sensitive permission; it does not expand the data the app collects.
- The permission is only meaningful on API 34+; on lower API levels the `connectedDevice` type is not used.
