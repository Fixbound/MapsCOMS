# Google Maps notification captures (Step 0)

This folder holds raw `onNotificationPosted` payloads from Google Maps. They are the
ground truth for the parser in `shared/src/main/kotlin/com/mapscoms/shared/parser/TransitDataParser.kt`.
`PROJECT.md` §11 Step 0 collects them before the parser patterns are final.

## How the capture works

`app/src/main/kotlin/com/mapscoms/app/service/TransitNotificationListenerService.kt` logs
each Google Maps (`com.google.android.apps.maps`) notification at `Log.d` with the tag
`MapsCOMS-Capture` using Android `Notification.EXTRA_*` bundle keys:

```
MapsCOMS-Capture: android.title=Next stop
MapsCOMS-Capture: android.text=Line C-1 · 3 stops · 8 min to 5 Av
MapsCOMS-Capture: android.bigText=You are now arriving at STOP_A. Next: STOP_B. 3 stops, 8 min. Line C-1
```

Full-text capture is enabled only in debuggable builds (`AGENTS.md` §9 forbids logging
notification text at INFO or exposing PII in release builds). In non-debuggable builds,
only field lengths are logged (`capture package=com.google.android.apps.maps ... lengths=...`).

## How to capture on a device

1. Install the `:app` debug build and open Google Maps for a transit trip.
2. Start the capture log:

   ```bash
   adb logcat -s MapsCOMS-Capture > docs/captures/$(date +%Y-%m-%d)-s22-01.log
   ```

3. Do one trip with at least: one boarding, one intermediate stop, one alight warning,
   one arrival. Each notification emits `android.title=`, `android.text=`, and/or
   `android.bigText=` lines.
4. Stop the log and check that it contains at least 4 `android.title=` / `android.text=`
   (or `android.bigText=`) capture groups.

## File naming and format

- Name: `YYYY-MM-DD-<device>-<n>.log`, for example `2026-11-13-s22-01.log`.
- Keep the raw `adb logcat` lines. Do not reformat them.
- One file per session. Never overwrite an existing capture.

## Redaction before commit

`AGENTS.md` §10 forbids committing real notification dumps with PII. Before you commit a
capture:

1. Replace real stop names with shape-preserving placeholders or synthetic equivalents:
   - Simple names: `STOP_A`, `STOP_B`, `STOP_C`
   - Complex shapes (when testing punctuation/digits): synthetic names preserving
     separators (`&`, `-`, `·`), digit groups, and accented characters (e.g. `5 Av & E 42 St`,
     `Pitt St - Camp St`, `María Zambrano`).
2. Keep route identifiers, stop counts, ETAs, and status phrasing intact so parser tests
   remain faithful.
3. Note in the first line of the file which names were replaced, so the fixture stays
   reviewable:

   ```
   # REDACTED: real stop names replaced with STOP_A..STOP_C and synthetic equivalents; shapes preserved.
   ```

## What to do with a new capture

1. Add it to this folder (redacted). `.gitignore` allows `docs/captures/*.log`.
2. Add one test per new payload shape to
   `shared/src/test/kotlin/com/mapscoms/shared/parser/TransitDataParserTest.kt`, using the
   redacted text as the fixture.
3. If a field the parser reads is missing or shaped differently, update the patterns in
   `TransitDataParser.kt` and record the change in a new ADR under `docs/adr/`.
