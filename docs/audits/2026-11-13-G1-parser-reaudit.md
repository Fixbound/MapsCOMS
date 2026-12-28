# Audit: G1-parser Re-audit

**Date**: 2026-11-13
**Goal**: G1-parser re-audit, feature F1 (`PROJECT.md` §6, §11) — verifying fixes for all blocking and non-blocking findings in [2026-10-13-G1-parser.md](file:///e:/Programacion/MapsCOMS/docs/audits/2026-10-13-G1-parser.md)
**Auditor**: `@verifier` (independent read-only verification of production/test/build files)
**Verdict**: **PASS**

All 12 blocking issues and all actionable non-blocking notes from the `2026-10-13` G1-parser audit are resolved and verified against source files and live Gradle test/build/lint runs.

## Prior Blocking Issues Resolution

| # | Prior Issue | Status | Verification Evidence |
|---|---|---|---|
| 1 | Wrong package filter (`com.google.maps`) | **RESOLVED** | [TransitNotificationListenerService.kt](file:///e:/Programacion/MapsCOMS/app/src/main/kotlin/com/mapscoms/app/service/TransitNotificationListenerService.kt#L35) sets `GOOGLE_MAPS_PACKAGE = "com.google.android.apps.maps"`, matching `PROJECT.md` §10 and `ADR-001-use-nlss.md`. |
| 2 | `Notification.EXTRA_TEXT` (and `EXTRA_TEXT_LINES`) missing | **RESOLVED** | [TransitNotificationListenerService.kt](file:///e:/Programacion/MapsCOMS/app/src/main/kotlin/com/mapscoms/app/service/TransitNotificationListenerService.kt#L42-L51) includes `Notification.EXTRA_TEXT` and `Notification.EXTRA_TEXT_LINES`; `:155-162` extracts `EXTRA_TEXT_LINES` safely via `getCharSequenceArray`. |
| 3 | `.gitignore` blocks `docs/captures/*.log` | **RESOLVED** | [.gitignore](file:///e:/Programacion/MapsCOMS/.gitignore#L117-L118) adds `!docs/captures/` and `!docs/captures/*.log`. Verified via `git check-ignore -v docs/captures/2026-11-13-s22-01.log` returning `.gitignore:118:!docs/captures/*.log`. |
| 4 | Capture `README.md` format mismatch | **RESOLVED** | [README.md](file:///e:/Programacion/MapsCOMS/docs/captures/README.md#L13-L37) aligns examples and verification instructions with `android.title=`, `android.text=`, and `android.bigText=` emitted by [TransitNotificationListenerService.kt](file:///e:/Programacion/MapsCOMS/app/src/main/kotlin/com/mapscoms/app/service/TransitNotificationListenerService.kt#L136). |
| 5 | No release guard on full-text logging | **RESOLVED** | [TransitNotificationListenerService.kt](file:///e:/Programacion/MapsCOMS/app/src/main/kotlin/com/mapscoms/app/service/TransitNotificationListenerService.kt#L111-L114) checks `(applicationInfo?.flags ?: 0) and ApplicationInfo.FLAG_DEBUGGABLE != 0` in `isDebuggableBuild()` and gates full-text `Log.d` at `:134-138`. |
| 6 | Full-text mode cannot detect truncation | **RESOLVED** | [TransitNotificationListenerService.kt](file:///e:/Programacion/MapsCOMS/app/src/main/kotlin/com/mapscoms/app/service/TransitNotificationListenerService.kt#L128-L132) unconditionally logs `lengths=$lengths` before the debuggable full-text block. |
| 7 | Route pattern truncates (`C-1` -> `C`) and false-matches | **RESOLVED** | [TransitDataParser.kt](file:///e:/Programacion/MapsCOMS/shared/src/main/kotlin/com/mapscoms/shared/parser/TransitDataParser.kt#L29-L31) uses `\b(?iu:route|línea|line)\b\s+([A-Z0-9]+(?:-[A-Z0-9]+)*)\b`. Verified by [TransitDataParserTest.kt](file:///e:/Programacion/MapsCOMS/shared/src/test/kotlin/com/mapscoms/shared/parser/TransitDataParserTest.kt#L127-L171) (`Line C-1` -> `"C-1"`, `Línea L5` -> `"L5"`, `"Follow the route to the library"` / `"Airline 5 terminal"` / `"Route To Downtown"` -> `null`). |
| 8 | Stop tokenizer drops digits, `&`, `-`, `_`, leading lowercase | **RESOLVED** | [TransitDataParser.kt](file:///e:/Programacion/MapsCOMS/shared/src/main/kotlin/com/mapscoms/shared/parser/TransitDataParser.kt#L39-L46) introduces `summaryToStopPattern` and expanded `tokenPattern` supporting digits, `&`, `-`, `'`, `’`, `.`, `_`, and accented letters. Verified by [TransitDataParserTest.kt](file:///e:/Programacion/MapsCOMS/shared/src/test/kotlin/com/mapscoms/shared/parser/TransitDataParserTest.kt#L115-L220). |
| 9 | Status stems order and overly broad `destinaci` stem | **RESOLVED** | [TransitDataParser.kt](file:///e:/Programacion/MapsCOMS/shared/src/main/kotlin/com/mapscoms/shared/parser/TransitDataParser.kt#L63-L81) replaces `destinaci`/`legad` with explicit `arrivalPhrases` (`"have arrived"`, `"has llegado"`, `"arrived at"`, `"llegado a"`) and `navigatingIndicators`. Verified by `testProceedToDestinationInStopsIsNavigating` and `testNowArrivingAtIsNavigatingNotArrived`. |
| 10 | `STOP_PATTERN` dead code / undocumented heuristics | **RESOLVED** | [TransitDataParser.kt](file:///e:/Programacion/MapsCOMS/shared/src/main/kotlin/com/mapscoms/shared/parser/TransitDataParser.kt#L34-L46) replaces dead `STOP_PATTERN` with active `delimiterPattern` + `summaryToStopPattern` and exposes both top-level `parse()` (`:238`) and `object TransitDataParser.parse()` (`:253-256`). |
| 11 | `parse` not called by production code | **RESOLVED** | [TransitNotificationListenerService.kt](file:///e:/Programacion/MapsCOMS/app/src/main/kotlin/com/mapscoms/app/service/TransitNotificationListenerService.kt#L15) imports and calls `parse(rawText, bigText)` at `:76`, updating `TransitDataRepository` and `WearDataSender`. |
| 12 | Missing audit file path | **RESOLVED** | Logged in dated audit files under `docs/audits/`. |

## Non-Blocking Notes Resolution

- **Stray `nul` file**: Removed; `Test-Path "\\?\e:\Programacion\MapsCOMS\nul"` returns `False`.
- **Redacted capture fixture**: [2026-11-13-s22-01.log](file:///e:/Programacion/MapsCOMS/docs/captures/2026-11-13-s22-01.log) added with zero PII and synthetic shape-preserving stop names (`STOP_A`..`STOP_C`, `5 Av & E 42 St`, `Pitt St - Camp St`).
- **Capture README redaction consistency**: [README.md](file:///e:/Programacion/MapsCOMS/docs/captures/README.md#L49-L53) distinguishes simple placeholders (`STOP_A`) from complex synthetic shapes (`5 Av & E 42 St`, `Pitt St - Camp St`, `María Zambrano`).

## Verification Evidence

- Command: `.\gradlew.bat :shared:test :app:testDebugUnitTest :wear:testDebugUnitTest --rerun-tasks --console=plain` -> `BUILD SUCCESSFUL` (exit code 0).
- Test XML [TEST-com.mapscoms.shared.parser.TransitDataParserTest.xml](file:///e:/Programacion/MapsCOMS/shared/build/test-results/test/TEST-com.mapscoms.shared.parser.TransitDataParserTest.xml): `tests="25" skipped="0" failures="0" errors="0"`.
- Zero `!!` and zero `GlobalScope` across `shared/src/`.
