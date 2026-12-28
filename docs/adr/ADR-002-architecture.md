# ADR-002: Architecture Pattern and Communication

**Status**: Accepted  
**Date**: 2026-10-13  
**Context**: G0-Scaffold phase

## Decision

1. Use **MVVM + Hilt** architecture for both `:app` and `:wear` modules.
2. Use **Wearable Data Layer** (Data Item + Message API) for phone-to-wear communication.
3. Use **StateFlow** for reactive UI state in ViewModels.

## Rationale

### MVVM + Hilt
- MVVM separates UI (Compose) from business logic (ViewModel) and data (Repository).
- Hilt provides compile-time safe DI with minimal boilerplate.
- `@HiltViewModel` and `@AndroidEntryPoint` are well-supported in Kotlin 2.1+.
- ViewModels survive configuration changes; Repository holds `StateFlow` for UI updates.

### Wearable Data Layer
- Native Android API for phone-wear communication.
- Data Item: persistent key-value pairs (used for transit data sync).
- Message API: one-way commands (used for navigation triggers).
- No third-party dependencies required.
- Works on Wear OS 6 (API 36) with `play-services-wearable:18.2.0`.

### StateFlow
- Lifecycle-aware: stops emitting when ViewModel is cleared.
- Hot stream: new collectors receive the latest value immediately.
- Preferred over LiveData in new Kotlin projects.
- Compatible with Compose `collectAsStateWithLifecycle()`.

## Consequences

- Both modules must implement identical Repository interfaces (in `:shared`) for data consistency.
- Wear module cannot initiate data requests to phone (Data Layer is phone-initiated).
- Hilt requires `ksp` plugin in both Android modules.
- StateFlow requires coroutines dependency in both modules.
