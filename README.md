# QuietShield

An Android app that decides whether an incoming call is spam **before the phone
rings**, and hangs up on the spam instead of letting it ring continuously.

The trick is not muting the ringer after the fact: Android 10+ hands an app the
caller's number through `CallScreeningService` the instant a call arrives. QuietShield
scores that number in a few milliseconds and answers with
`setDisallowCall(true)` + `setRejectCall(true)` — the call is gone before a single
ringtone plays. Real callers (contacts, delivery drivers, the hospital calling you
back) ring exactly as before.

## What is in this repository

| Path | What it is |
| --- | --- |
| `android/` | The app: Kotlin + Jetpack Compose, `minSdk 29`, `targetSdk 34` |
| `prototype/index.html` | Clickable prototype of the three screens — open it in any browser |
| `android/tools/` | Verification scripts (see [Verifying without Android Studio](#verifying-without-android-studio)) |
| `docs/` | Architecture, privacy, Play Store compliance, and the build phases |
| `Alarm Clock.py` | The original terminal alarm clock this repo started with — still works |

## The three screens

**Home** — one master toggle, *Blocked Today* / *Rings* counters, and a
reverse-chronological list of every screened call with its verdict badge.

**Blocking & UX Rules** — what to do when spam is detected (*hang up immediately*,
*silence & send to voicemail*, or *warning banner only*), four smart filters
(scams & fraud, telemarketers & robocalls, unknown international, and a locked-on
"always allow saved contacts"), plus a sensitivity slider at 50% / 75% / 95%.

**Caller Report** — the 0–100 risk score, category tags with report counts, a
one-tap **Mark as Safe**, and a timeline showing how long screening took.

There is also **Lookup** (score any number through the same engine, with the full
reason list) and **Settings** (permissions, personal block/allow lists, database
info, data deletion).

## How a call is scored

The engine is pure Kotlin with no Android APIs, so it is unit-testable on the JVM.
Decision order is also the safety story:

1. **Master switch off** → everything rings.
2. **Saved contact** → rings. Always, when the safeguard is on.
3. **Personal allowlist** → rings.
4. **Personal blocklist** → hung up, no questions asked.
5. **Offline database** (exact number, then longest prefix) → hang up / silence.
6. **Heuristics** → score, acted on only above your sensitivity threshold.

Heuristic signals and their weights:

| Signal | Points |
| --- | --- |
| Caller ID verification failed (STIR/SHAKEN, Android 11+) | +38 |
| Caller ID verified by the carrier | −38 |
| Copies your own number prefix ("neighbour spoofing") | +26 |
| Impossible number format (not 7–15 digits) | +34 |
| Sequential digits (`1234567890`) | +30 |
| Five or more identical digits in a row | +18 |
| International origin (when that filter is on) | +16 |
| Three or more calls in a few minutes | +22 |
| Not in your contacts | +12 |
| Calling back within 3 minutes | −30 |

Two deliberate fail-safe rules:

* A verdict is never reached from a missing fact. Without `READ_CONTACTS`, an
  unknown number is simply unknown — the app does not assume it is spam.
* Any exception in the screening path **fails open**: the call rings. A filter bug
  must never cost you a real call. Emergency numbers and anything under four
  digits are never screened at all.

## Build and run

```bash
# 1. Open the project
#    Android Studio → Open → android/   (Gradle sync creates the wrapper on first run)

# 2. Or from the command line, if you have Gradle 8.7+ installed:
cd android
gradle wrapper          # generates gradlew (the wrapper jar is not committed)
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest    # 21 engine vectors + number-parsing tests

# 3. Install
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

The wrapper `.jar` is intentionally not in the repo (binary blob); Android Studio
generates it on first sync, or `gradle wrapper` does it if you have Gradle.

On the device: open QuietShield → **Turn on protection** → Android asks you to make
it the default *Caller ID & spam app* (`ROLE_CALL_SCREENING`). Optionally grant
contacts access so saved numbers always ring, and notifications for the silent
"spam blocked" summary.

## Verifying without Android Studio

This sandbox has no JDK, Android SDK or Gradle, so **the Kotlin has not been
compiled here** — that is what `./gradlew assembleDebug` is for on your machine.
What *was* verified is everything that can be checked statically or in another
runtime:

```bash
./verify.sh          # runs all three checks below
```

| Script | Checks |
| --- | --- |
| `android/tools/verify_project.py` | Every `R.string.*`/`@drawable/*` reference resolves, every package matches its folder, every in-project import resolves, manifest components exist, braces balance, forbidden scope-only imports, `spam_db.json` is valid |
| `android/tools/engine_model.py` | Re-derives all 21 decision vectors from the **actual weights in `SpamEngine.kt`** (read by regex, so it cannot drift) |
| `android/tools/check_prototype.py` | Prototype weights and database equal the Kotlin ones, both script blocks parse, and the prototype engine reproduces all 21 vectors under Node |

`SpamEngineTest.kt` is generated from `android/tools/engine_vectors.json` by
`gen_engine_tests.py`, so the JVM test and the cross-checks assert identical
expectations.

## Limitations worth knowing

* **Android only.** iOS exposes no equivalent: `CallKit` can block numbers from a
  synced list, but third-party apps cannot inspect and hang up an arbitrary
  in-progress call the way `CallScreeningService` allows.
* **Carrier calls only.** WhatsApp/Signal/VoIP calls never reach a screening service.
* **"Warning banner only" cannot draw on the system call screen** — Android gives
  no such hook — so that mode posts a silent notification instead and lets the call ring.
* **The bundled database is sample data** (9 numbers, 3 prefixes) so the app works
  offline out of the box. Swap `android/app/src/main/assets/spam_db.json` for a real
  feed; see `docs/ARCHITECTURE.md`.
* Some manufacturers restrict the Caller ID & spam role. The app detects this and
  explains it rather than failing silently.

## Privacy

Numbers are matched entirely on the device. No number, contact, call history or
verdict is uploaded anywhere — there is no network code in the app at all. Details
in `docs/PRIVACY.md`.

## Documents

* [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) — modules, latency budget, how to add a synced database or a cloud tier safely
* [`docs/PRIVACY.md`](docs/PRIVACY.md) — what is stored, what is not, permission table
* [`docs/PLAY_COMPLIANCE.md`](docs/PLAY_COMPLIANCE.md) — call-screening policy, required disclosures, device test matrix
* [`docs/PHASES.md`](docs/PHASES.md) — the ten-week plan mapped against what exists today

## The original alarm clock

`Alarm Clock.py` is untouched and still runs:

```bash
python3 "Alarm Clock.py"      # enter HH:MM in 24-hour time
```

It is a nice little irony that the repo is named after it: QuietShield is, in a
sense, an alarm clock that decides *not* to ring.
