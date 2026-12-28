# Audit Report — Priority 1 & 2 Plans and Live-Test Bug Fixes

- **Date**: 2026-11-13
- **Auditor**: Independent Read-Only Verification
- **Scope**: Priority 1 & 2 feature plans (`SCOPE.md` F-01–F-20), cross-device controls, live-test bug fixes, and Gradle verification (`:shared:test`, `:app:testDebugUnitTest`, `:wear:testDebugUnitTest`, `lintDebug`).
- **Verdict**: **FAIL (2 blocking defects + 3 unimplemented Priority 2 items)**

---

## 1. Priority 1 & 2 Feature Audit (`SCOPE.md`)

### Priority 1 (`:shared`, `:app`, and cross-device reliability)
| ID | Feature | Status | Evidence |
|---|---|---|---|
| F-01..F-05 | Shared `TRANSFER` phase, `isStalled`, `isGenericCountdown`, protocol payloads (`AlertPayload`, `StopMonitoringPayload`, `RemoteLaunchPayload`), `WearablePaths`, transfer regexes & tests | **PASS** | `shared/src/main/kotlin/com/mapscoms/shared/model/TransitData.kt`, `TransitDataParser.kt` |
| F-06 | Phone diagnostic UI & checks | **PASS** | `app/src/main/kotlin/com/mapscoms/app/diagnostic/DefaultPhoneDiagnosticProvider.kt`, `SettingsScreen.kt:151` |
| F-07 | Redacted notification capture & export | **PASS** | `app/src/main/kotlin/com/mapscoms/app/data/NotificationCaptureRepository.kt`, `NotificationRedactor.kt` |
| F-08 | Remote watch auto-launch when phone app opens / navigation starts | **PASS** | `app/src/main/kotlin/com/mapscoms/app/MainActivity.kt:106`, `TransitNotificationListenerService.kt:150`, `WearDataListenerService.kt:84-99` |
| F-09 / F-17 | Notification `"Detener monitoreo"` button & clean close on phone and watch | **PARTIAL (FAIL on watch close)** | Phone closes via `TransitForegroundService.kt:120-141` + `app/MainActivity.kt:56,88` (`finishAndRemoveTask()`). Watch `WearDataListenerService.kt:101-107` only clears repo & cancels notification; **does not finish/close `wear/MainActivity`**. |
| F-10 | Stalled / tunnel tracking (`>90s`) | **PASS** | `app/src/main/kotlin/com/mapscoms/app/data/TransitDataRepository.kt:283`, `NavigationScreen.kt:338-357` |
| F-11 | Generic countdown timeline fallback | **PASS** | `app/src/main/kotlin/com/mapscoms/app/data/TransitDataRepository.kt:186-229`, `NavigationScreen.kt:360-374` |
| F-12 | Clean reset of visited stops on leg/line change | **PASS** | `app/src/main/kotlin/com/mapscoms/app/data/TransitDataRepository.kt` |

### Priority 2 (Wear OS capabilities)
| ID | Feature | Status | Evidence |
|---|---|---|---|
| F-13 | Ambient Mode (`AmbientLifecycleObserver` + AOD UI) | **PASS** | `wear/src/main/kotlin/com/mapscoms/wear/MainActivity.kt:63-100`, `NavigationScreen.kt:93,577` |
| F-14 | 4 distinct haptic patterns + test trigger | **PASS** | `wear/src/main/kotlin/com/mapscoms/wear/haptics/VibrationAlertManager.kt:71-76,129` |
| F-15 | Wear OS `DiagnosticScreen` | **NOT IMPLEMENTED** | No `DiagnosticScreen` in `wear/src/main/kotlin/`; only a `"Probar alerta"` chip exists in `IdleContent` (`NavigationScreen.kt:263-279`). |
| F-16 | Transfer & generic timeline UI | **PASS** | `NavigationScreen.kt:360-374,521-574` |
| F-18 | Wear OS Tile (`TransitTileService`) | **NOT IMPLEMENTED** | Missing from `wear/src/main/kotlin/` |
| F-19 | Watch Face Complication (`TransitComplicationService`) | **NOT IMPLEMENTED** | Missing from `wear/src/main/kotlin/` |

---

## 2. Live-Test Bug Audit

| Bug | Description | Status | Evidence & Notes |
|---|---|---|---|---|
| **Bug 1** | Bilingual Maps Beta subte/bus notifications breaking stops & putting destination as current stop | **PASS** | `destinationActionPattern`, `nextStopRemainingPattern`, `TransitLineColors.resolveSubteStopsByRemainingCount` (`TransitLineColors.kt:431`), and `isGenericCountdown` fallback (`TransitDataRepository.kt:186-229`). |
| **Bug 2** | Watch app goes to background as soon as screen turns off | **PASS** | `wear/MainActivity.kt:63-100,140-163` registers `AmbientLifecycleObserver` and only schedules `moveTaskToBack(true)` when opened via `EXTRA_WAKE_ALERT` + `EXTRA_AUTO_BACKGROUND = true`. |
| **Bug ?** | Walking leg shows `"Sale en X min"` instead of walking duration; bus numbers appended to stops | **PASS** | `WalkingLegContent` (`NavigationScreen.kt:405-463`) displays `"Caminá al destino"` / `"$eta min a pie"`; `parentheticalBusRoutesPattern` & `shortenStopName` strip route lists and invert house-number-first addresses. |
| **Bug 3** | App launcher icon became plain white | **PASS** | `app/src/main/res/values/colors.xml` & `wear/src/main/res/values/colors.xml` set `ic_launcher_background` to `#0F172A`; `ic_notification.xml` added in `wear/src/main/res/drawable/`. |
| **Bug 4** | Bus 1-stop alighting alert missed (`"Next stop · 1 min"`) | **PASS** | `nextStopRemainingPattern` (`TransitDataParser.kt:62,411`) sets `remainingStops = 1`; `VibrationAlertManager.triggerAlert` (`VibrationAlertManager.kt:94-103`) fires on transition from `2` to `1`. |
| **Bug 5** | Destination arrival (`ARRIVED`) not shown when Maps removes notification; watch jumps straight to Idle | **FAIL (Race condition)** | `TransitNotificationListenerService.kt:160-175` sends `MSG_NAV_ENDED` with `reason = "ARRIVED"`, and `WearDataListenerService.kt:124-140` sets `NavigationStatus.ARRIVED`. **However**, `wear/MainActivity.kt:182-186` also registers a `MessageClient` listener while in foreground and unconditionally executes `transitDataRepository.clear()` on `MSG_NAV_ENDED`, wiping out the `ARRIVED` UI state. |

---

## 3. Quality Gates & Spec Integrity

- **G1 / G2 / G3**: Executed `.\gradlew.bat :shared:test :app:testDebugUnitTest :wear:testDebugUnitTest lintDebug --console=plain` -> **BUILD SUCCESSFUL** (exit code 0, 84 tasks).
- **Repo Integrity (`AGENTS.md` §10)**: `git status --short` shows `PROJECT.md` has uncommitted modifications (`M PROJECT.md`) relative to `HEAD`.

---

## 4. Required Remediation

1. **Fix `wear/MainActivity.kt:176-187` (`Bug 5` + `F-09`/`F-17`)**:
   - On `WearablePaths.MSG_NAV_ENDED`: decode `NavigationEndedPayload`; if `reason == "ARRIVED"`, do **not** call `transitDataRepository.clear()` (let `NavigationViewModel` show `DestinationReached` and auto-clear after 5s).
   - Handle `WearablePaths.MSG_STOP_MONITORING` (or broadcast from `WearDataListenerService`) so `wear/MainActivity` calls `finishAndRemoveTask()` when the user stops monitoring from the phone notification.
2. **Decide on Priority 2 missing items (`F-15`, `F-18`, `F-19`)**:
   - Implement `DiagnosticScreen`, `TransitTileService`, and `TransitComplicationService` in `:wear` if still desired in scope.
