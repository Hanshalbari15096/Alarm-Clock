# Build plan → what exists today

The original ten-week plan, mapped against the code in this repository.

## Phase 1 — UX architecture & permission onboarding  ✅ built

* Three screens plus Lookup and Settings, implemented in Compose against the mockups
  (dark navy header, white cards, 0–100 score ring, pill badges).
* Onboarding explains *why* the Caller ID & spam role is needed **before** triggering
  the system dialog, and treats contact access as optional.
* Zero-false-positive rule implemented as ordering, not good intentions: contacts →
  allowlist → blocklist → database → heuristics, with contacts checked first and the
  repeat-caller passthrough as a second safety net.
* `prototype/index.html` is the clickable wireframe — same engine, runs in a browser.

## Phase 2 — Core call interception (MVP)  ✅ built

* `QuietShieldScreeningService` registered with `BIND_SCREENING_SERVICE` and the
  `android.telecom.CallScreeningService` intent filter.
* `ROLE_CALL_SCREENING` requested through `RoleManager`, with an explanation when an
  OEM does not offer the role.
* Instant rejection: `setDisallowCall(true)`, `setRejectCall(true)`,
  `setSilenceCall(true)`, `setSkipCallLog(false)` (the system call log keeps the call
  for transparency) and `setSkipNotification(true)` (Android's noisy missed-call alert
  is replaced by one silent summary).
* Latency is measured with `SystemClock.elapsedRealtime()` around the decision and
  stored per call, so the **Caller Report** shows the real number ("Screened in 4ms")
  rather than a claim.

## Phase 3 — Multi-layer detection  ✅ tiers 1–2, ⏳ tier 3 by design

* **Tier 1 (rules, ~0 ms):** contacts, personal allowlist, personal blocklist,
  emergency and short-code guards.
* **Tier 2 (offline database, parsed at process start):** exact number first, then
  longest prefix. 9 numbers + 3 prefixes ship as sample data; the loader and index are
  ready for a signed, daily-synced feed (`docs/ARCHITECTURE.md`).
* **Signals:** STIR/SHAKEN attestation (`callerNumberVerificationStatus`, Android 11+),
  neighbour spoofing, impossible formats, sequential/repeating digit patterns,
  international origin, call bursts, repeat-caller trust, quiet hours.
* **Tier 3 (cloud/ML) is deliberately not on the call path.** The interface is designed
  so a reputation API can be queried *after* the verdict and cached for the next call —
  a network stall can never decide a dropped call.

## Phase 4 — UX polish, recovery & privacy  ✅ built

* **One-tap undo:** *Mark as Safe* writes the number to the allowlist, removes it from
  the blocklist and keeps the log entry, so a false positive is fixed in one tap.
* **Silent logging:** the block notification uses an `IMPORTANCE_MIN` channel with sound
  and vibration disabled; it deep-links straight to the caller report.
* **Privacy-first:** no `INTERNET` permission in the manifest at all — on-device matching
  is a structural guarantee, not a promise. Backup exclusions keep the log off cloud sync.
* **Reason transparency:** every screen shows the exact signals and their point values,
  so the user can see *why* a call was dropped.

## Phase 5 — Testing & store release  🟡 prepared, not shipped

* JVM unit tests: 21 engine vectors + 15 number-parsing cases, generated from a single
  JSON source of truth and cross-checked by `android/tools/engine_model.py`.
* `docs/PLAY_COMPLIANCE.md`: permission rationale (role instead of `READ_CALL_LOG`),
  in-app disclosure checklist, reviewer script and the device matrix (dual SIM,
  airplane mode, emergency numbers, OEM role restrictions).
* Remaining human steps: build with the Android SDK, run the device matrix, sign, and
  publish to an internal testing track first.

## Deliberate deviations from the plan

| Plan said | Built instead | Why |
| --- | --- | --- |
| Jetpack Compose **or** Flutter/RN | Kotlin + Compose | One language for the engine and the UI; no bridge to keep in sync. |
| Room/SQLite for the spam database | JSON asset parsed into memory | A few kilobytes fit in memory; parsing once per process avoids KSP in the build and keeps the decision path allocation-light. Room remains a drop-in later for the call log only. |
| Warning banner on the call screen | Silent notification + normal ring | Android exposes no hook for third-party UI on the system call screen; pretending otherwise would be a broken feature. |
| Cloud reputation lookup in the pipeline | Deferred to a post-verdict cache | The 5-second `CallScreeningService` budget must never depend on a network round-trip. |
