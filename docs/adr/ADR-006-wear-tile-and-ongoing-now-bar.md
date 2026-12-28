# ADR-006: Wear OS Tile and Ongoing Activity Now Bar Integration

- **Status**: Accepted
- **Date**: 2026-11-13

## Context
Users need to glance at active transit progress (remaining stops and ETA) directly from the watch carousel without opening the full app, and see a live pill in the Wear OS 5+ / One UI 8 Watch Now Bar.

## Decision
Add official AndroidX Jetpack Wear OS libraries to `:wear`:
- `androidx.wear.tiles:tiles:1.6.2`
- `androidx.wear.protolayout:protolayout:1.4.2`
- `androidx.wear.protolayout:protolayout-material:1.4.2`
- `androidx.wear:wear-ongoing:1.1.0`

No new Android permissions are required (`POST_NOTIFICATIONS` is already declared in `:wear`).

## Consequences
- `:wear` provides `TransitTileService` for the Wear OS tile carousel.
- `:wear` publishes an `OngoingActivity` notification during active navigation (`NavigationStatus.NAVIGATING`) so One UI Watch Now Bar / Wear OS surfaces a live pill with remaining stops and ETA, and cancels it on arrival or stop.
