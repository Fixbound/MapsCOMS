# ADR-001: Use NotificationListenerService (Approach 1)

**Status:** Accepted

## Context

MapsCOMS needs to read Google Maps public transport navigation notifications. There is no public transit API. The app must passively observe notifications.

## Decision

Use NotificationListenerService (NLSS) to observe notifications from `com.google.android.apps.maps`. Filter for navigation notifications and extract raw text.

## Consequences

- No third-party APIs required.
- Country-agnostic.
- No root access needed.
- Google Maps notification format is not a public API and may change. Parsing logic must be resilient to format changes.
