# ADR-003: Use FOREGROUND_SERVICE_CONNECTED_DEVICE for the Phone Foreground Service

**Status:** Accepted

## Context

Android 14 (API 34) requires foreground services to declare a `foregroundServiceType`. The NLSS must run in a foreground service to remain active. The service monitors a connected device (the Wear OS watch) for transit data delivery.

## Decision

Use `FOREGROUND_SERVICE_CONNECTED_DEVICE` as the foreground service type. This type is designed for services that interact with connected devices such as wearables.

## Consequences

- Correct type for wearable communication.
- Complies with Android 14+ requirements.
- Requires `FOREGROUND_SERVICE_CONNECTED_DEVICE` permission in manifest.
- Only available on API 34+; must handle lower API levels with `FOREGROUND_SERVICE` as fallback.
