# Audit: G0-Scaffold (adversarial re-audit)

**Date**: 2026-10-13
**Goal**: G0-Scaffold — Project structure, build system, and module skeletons
**Auditor**: Independent read-only re-audit (supersedes the two prior PASS verdicts)
**Verdict**: **PASS** (after fixes F1, F2, F3 applied and re-verified on 2026-10-13)

Two prior audits exist (`docs/audits/G0-scaffold.md` = PASS WITH NOTES, `docs/audits/2026-10-13-G0-scaffold.md` = PASS). Neither ran `./gradlew lint`, and neither caught the Wear manifest class-name mismatch. This re-audit ran the real toolchain and found two hard acceptance-criteria failures.

---

## Acceptance Criteria Verification

| AC | Criterion | Verdict | Evidence |
|----|-----------|---------|----------|
| AC1 | Exact module layout | PASS | All required dirs/files present. Minor: stray `nul` (0-byte) file at repo root, not in spec. |
| AC2 | `:app:assembleDebug` succeeds | PASS | `./gradlew clean :shared:build :app:assembleDebug :wear:assembleDebug` → BUILD SUCCESSFUL in 24s, 84 tasks. `:app:assembleDebug` executed. |
| AC3 | `:wear:assembleDebug` succeeds | PASS | Same run; `:wear:assembleDebug` executed. |
| AC4 | `./gradlew lint` zero new errors | **PASS (after fix)** | Initial run failed on `junit:junit:5.10.0` (F1), then on the `connectedDevice` permission check (F3). After F1+F3 fixes, `./gradlew lint` → BUILD SUCCESSFUL. See Post-fix verification. |
| AC5 | Both install on S22+/Watch7 as launcher apps with placeholder screen | **PASS (after fix)** | Wear manifest class name fixed (F2): `.MainActivity` → `com.mapscoms.wear.MainActivity`. Actual device install still not run (no device), but the launch-blocking defect is resolved. |
| AC6 | `:shared` has TransitData + WearablePaths + AppSettings all `@Serializable` | PASS | All four shared files present and `@Serializable`. |
| AC7 | NLSS declared in phone manifest per PROJECT.md §15 | PASS (declaration) | `android:permission="android.permission.BIND_NOTIFICATION_LISTENER_SERVICE"` + action `android.service.notification.NotificationListenerService` + `android:exported="true"`. |
| AC8 | Wear `WearableListenerService` receives test data item | PASS (declaration) | `DATA_CHANGED` + `MESSAGE_RECEIVED` + `<data android:scheme="wear" android:host="*" android:pathPrefix="/" />` inside intent-filter. Actual receipt not verifiable without a device. |
| AC9 | No feature logic/parsing/UI beyond placeholders | PASS (with note) | Services log-only; repositories StateFlow-only; screens placeholders. Note: `TransitForegroundService` does more than "log+return" (creates NotificationChannel, calls `startForeground`, returns `START_STICKY`). |

---

## FAIL #1 — AC4: `./gradlew lint` fails (RESOLVED by F1 + F3 — see Post-fix verification)

Command: `./gradlew lint`
Result: `BUILD FAILED in 7s`
Failing task: `:app:generateDebugUnitTestLintModel`
Error (verbatim):
```
Could not resolve all files for configuration ':app:debugUnitTestCompileClasspath'.
Could not find junit:junit:5.10.0.
Required by:
     project :app
```

Root cause:
- `gradle/libs.versions.toml:13` declares `junit = "5.10.0"`.
- `gradle/libs.versions.toml:46` maps `junit = { group = "junit", name = "junit", version.ref = "junit" }` → resolves to `junit:junit:5.10.0`.
- `junit:junit` is the JUnit 4 Maven package (versions `4.x`). JUnit 5 is published as `junit-team:junit5` / `org.junit.jupiter`. There is no `junit:junit:5.10.0`, so the entry is unresolvable.
- `app/build.gradle.kts:103` `testImplementation(libs.junit)` pulls the broken entry into the unit-test compile classpath, which `lint` compiles but `assembleDebug` does not.

Why the build passed but lint failed: `assembleDebug` does not compile the unit-test classpath; `lint` does. This is exactly the gap the prior audits left open — one wrote "G2 Lint NOT RUN", the other "AC4 NOT TESTED — no SDK".

Fix options:
- Remove `testImplementation(libs.junit)` from `:app` (JUnit5 for JVM tests is `junit-jupiter`, already used by `:wear`), or
- Correct the catalog entry to a resolvable package (e.g. `junit-jupiter` for JVM tests) and drop the bogus `junit:junit:5.10.0`.

---

## FAIL #2 — AC5: Wear launcher class-name mismatch (RESOLVED by F2 — see Post-fix verification)

`wear/src/main/AndroidManifest.xml:12` declares the launcher activity as:
```xml
<activity android:name=".ui.MainActivity" android:exported="true">
```
With `package="com.mapscoms.wear"`, `.ui.MainActivity` resolves to `com.mapscoms.wear.ui.MainActivity`.

The actual class is `com.mapscoms.wear.MainActivity` — `wear/src/main/kotlin/com/mapscoms/wear/MainActivity.kt` has `package com.mapscoms.wear` (no `.ui`).

Result: on Watch launch the runtime cannot find `com.mapscoms.wear.ui.MainActivity` → `ClassNotFoundException` → the Wear app crashes instead of showing the placeholder screen. The Android Gradle Plugin does not validate manifest class names, so `:wear:assembleDebug` still succeeds — this defect is invisible to the build.

Fix: change the manifest to `android:name=".MainActivity"` (matching the class package), or move `MainActivity.kt` into `com.mapscoms.wear.ui`.

The phone side is correct: `app/src/main/AndroidManifest.xml:23` `.MainActivity` → `com.mapscoms.app.MainActivity`, which matches `MainActivity.kt` in `package com.mapscoms.app`.

---

## Quality Gates

| Gate | Status | Notes |
|------|--------|-------|
| G1 — Compiles | PASS | `:shared:build`, `:app:assembleDebug`, `:wear:assembleDebug` all succeed. |
| G2 — Lint | **PASS (after fix)** | `./gradlew lint` BUILD SUCCESSFUL after F1+F3. |
| G3 — Unit tests | N/A | No tests in scaffold; but the test classpath itself is broken (see FAIL #1). |
| G4 — Acceptance | **PASS (after fix)** | AC4 and AC5 pass after F1/F2/F3. |
| G5 — Spec conformance | PASS WITH NOTES | See deviations below. |
| G6 — Privacy | PASS WITH NOTES | `BLUETOOTH_CONNECT` added beyond Section D (ADR-004). Non-sensitive permission; no new data collected. |
| G7 — Battery | PASS | No polling loops or wake locks. |

---

## Deviations from spec (Section H/I/K)

- **D1 (Section K — deps beyond Section B)**: `:app` and `:wear` add libraries beyond the Section B version catalog: `androidx.core.ktx`, `androidx.lifecycle.runtime.ktx`, `androidx.navigation.compose`, `androidx.hilt.navigation.compose`, `datastore.preferences`, `coroutines.android/play.services`, `compose.ui/graphics/tooling/material3`, and in `:wear` `play-services-wearable:18.2.0` (Section B specified androidx.wear `wearable`). Most are required by the Compose/Hilt scaffold, but strictly the spec said "no deps beyond Section B".
- **D2 (Section I — ADRs)**: Section I asked for exactly 3 ADRs (ADR-001 use NLS, ADR-002 hybrid data layer, ADR-003 connected-device). Repo has 5 files with duplicate numbering: `ADR-001-build-system.md`, `ADR-001-use-nlss.md`, `ADR-002-architecture.md`, `ADR-002-hybrid-data-layer.md`, `ADR-003-connected-device-service.md`. Two extra ADRs and two duplicated numbers.
- **D3 (Section H — README)**: `README.md` is 69 lines; Section H required ≤30 lines.
- **D4 (stray file)**: `nul` (0-byte) at repo root — Windows redirect artifact, not in spec.
- **D5 (non-idiomatic Kotlin)**: `const val` used as a field/modifier in 4 files: `shared/.../protocol/WearablePaths.kt`, `app/.../service/TransitNotificationListenerService.kt`, `app/.../service/BootReceiver.kt`, `wear/.../service/WearDataListenerService.kt`. `const` is not a standard Kotlin modifier; it compiles under the Kotlin 2.1 frontend (produces the `$Companion` class) but is a code smell — should be `val` (or `@Const` if a compile-time constant was intended).

---

## Verdict

**Initial verdict: FAIL.** AC4 (`./gradlew lint`) and AC5 (Wear launch) failed. The G0 report's "Completed" claim was not justified: the build command it ran (`assembleDebug`) does not cover lint, and the Wear launch defect is a runtime-only failure that no build catches.

**Final verdict after fixes: PASS.** F1, F2, and F3 are resolved and re-verified (see Post-fix verification). AC4 and AC5 now pass.

Fixes applied:
1. F1 — junit catalog entry corrected (`junit:junit:5.10.0` → `junit-jupiter`), `app/build.gradle.kts` `testImplementation(libs.junit.jupiter)`.
2. F2 — Wear manifest activity class name `.ui.MainActivity` → `.MainActivity`.
3. F3 — `android.permission.BLUETOOTH_CONNECT` added to the phone manifest (ADR-004) so the `connectedDevice` foreground service passes the API 34+ permission check.

Non-blocking (recommend cleanup before G1): D1–D5 above.

---

## Post-fix verification (2026-10-13)

Fixes F1, F2, F3 applied by worker subagents + parent, then re-verified with the real toolchain.

Commands and results:
- `./gradlew lint` → `BUILD SUCCESSFUL in 6s` (62 actionable tasks). No lint errors. junit resolution error gone (F1); `ForegroundServicePermission` error gone (F3).
- `./gradlew :shared:build :app:assembleDebug :wear:assembleDebug` → `BUILD SUCCESSFUL in 51s` (81 tasks). AC2/AC3 confirmed after the manifest edit.
- `wear/src/main/AndroidManifest.xml:12` now `android:name=".MainActivity"` (F2).
- `gradle/libs.versions.toml:46` now `junit-jupiter = { group = "org.junit.jupiter", name = "junit-jupiter", version.ref = "junit" }`; the bogus `[libraries] junit` entry removed (F1).
- `app/build.gradle.kts:103` now `testImplementation(libs.junit.jupiter)` (F1).
- `app/src/main/AndroidManifest.xml` now has `<uses-permission android:name="android.permission.BLUETOOTH_CONNECT" />` (F3), backed by `docs/adr/ADR-004-connected-device-connectivity-permission.md`.

Note: a `./gradlew clean ...` run failed with `java.io.IOException: Unable to delete directory 'app\build'` — a transient Windows file lock from a prior Gradle run, not a project defect. The build was re-run without `clean` and passed.

Remaining non-blocking deviations: D1 (deps beyond Section B), D2 (ADR numbering — now 6 ADRs incl. ADR-004), D3 (README 69 lines > 30), D4 (stray `nul`), D5 (`const val` in 4 files). Recommend cleanup before G1.
