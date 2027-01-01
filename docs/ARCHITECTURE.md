# Architecture

## The constraint everything follows from

`CallScreeningService.onScreenCall()` must call `respondToCall()` or Android gives
up and handles the call itself. The platform budget is 5 seconds; in practice you
want an answer in **well under 150 ms** so no ringtone ever starts. That rules out
network calls on the decision path and rules out anything that can block on disk.

So the design is: **decide from memory, in microseconds; do the slow things
afterwards on a background thread.**

The one deliberate exception is Phase X: when the local engine says a call may
ring, the service will wait for a *bounded* line-type lookup (cache hit ≈ 0 ms,
network ≤ 1 s, whole step ≤ 1.5 s) rather than answering blind. A call the local
engine already blocks is still answered instantly. See
[Two-stage screening](#two-stage-screening-phase-x).

## Call path

```
Incoming call
   │
   ▼
QuietShieldScreeningService.onScreenCall(details)          ← system thread
   │  • ignore outgoing / self-managed calls, emergency numbers, <4 digits
   │  • read settings from an in-memory StateFlow
   │  • ContactsResolver (targeted PhoneLookup, cached per number)
   │  • SpamDatabaseIndex (already parsed into maps at process start)
   ▼
SpamEngine.evaluate(ScreeningInput) → ScreeningResult      ← pure Kotlin, no I/O
   ▼
respondToCall(CallResponse)                                 ← the only thing that matters
   │
   └─► backgroundExecutor: append CallLogEntry, post silent notification
```

`QuietShieldApplication` is created once per process, so the JSON database, the
`SharedPreferences`-backed settings and the log are all warm before the first call
arrives. `respondToCall` is invoked exactly once, and the whole block is wrapped so
that **any failure falls through to "let it ring"**.

## Modules

| Package | Responsibility |
| --- | --- |
| `engine/` | Pure Kotlin. `PhoneNumber` (normalisation), `SpamEngine` (scoring), `Models.kt` (settings, input, result). No Android imports — this is the unit-tested core. |
| `data/` | `SettingsStore` (settings + blocklist + allowlist), `CallLogStore` (JSON log + stats), `SpamDatabaseLoader` (asset → in-memory index), `ContactsResolver`, `BlockNotifier`. |
| `data/local/` | Room database `quietshield.db`, table `phone_lookup_cache` (30-day cloud answers). |
| `data/cloud/` | `BoltScraperClient` (OkHttp, 1 s cap) and `CloudLookupRepository` (cache-first, fail-safe). |
| `engine/` (Phase X) | `LineType` + `LineTypePolicy` — pure parsing and the three explicit switches. |
| `service/` | `QuietShieldScreeningService` — the platform boundary. |
| `ui/` | Compose screens, a custom string-route navigator, theme and shared components. |
| `MainActivity` | Owns the two things only an Activity can do: `ROLE_CALL_SCREENING` and runtime permissions. |

## Why the ordering in `SpamEngine`

```
protection off → contact → allowlist → blocklist → database → heuristics
```

Trust wins over suspicion at every step: a saved contact is never scored, and the
allowlist is checked before the blocklist is even read. The one exception is
deliberate — an allowlisted number still beats a blocklisted one, so if you ever add
the same number to both lists, **the phone rings**. Losing a call is worse than
hearing one.

Heuristics only ever *contribute* to a score. They cannot block anything until the
score crosses the user's sensitivity threshold (50 / 75 / 95).

## Privacy by construction

There is no HTTP client, no analytics SDK and no `INTERNET` permission in the
manifest. `docs/PRIVACY.md` has the full data inventory.

## Storage choices

* `SharedPreferences` + `org.json` for settings, lists and the log (capped at 200
  entries). Write volume is a handful of calls per day; a full Room/SQLite stack
  would add KSP to the build for no benefit. If the log ever needs queries or
  pagination, swap `CallLogStore` — nothing else touches storage.
* The spam database is a JSON asset parsed once into `Map<String, SpamEntry>` plus a
  prefix list sorted longest-first.

## Adding a real database feed

The bundled asset is sample data. To ship a real one:

1. Keep the JSON shape of `app/src/main/assets/spam_db.json` (`numbers[]`,
   `prefixes[]`, `version`, `updated`) so `SpamDatabaseLoader` keeps working.
2. Download the file on Wi-Fi in a `WorkManager` job, verify its signature, write it
   to app storage, then swap the index atomically:
   `application.database = loader.load(file)`.
3. Bump `version` so Settings can show the user how stale the data is.
4. Hash numbers (SHA-256) end-to-end if the source is community-reported, and send
   only the hash on lookup. Never upload the contact book.

## Two-stage screening (Phase X)

The local engine always runs first, because it is the only part that can answer in
microseconds. What happens next depends on its verdict:

```
onScreenCall(details)
   │
   ├── stage 1: SpamEngine.evaluate(...)          → blocked / silenced?
   │        yes → respondToCall immediately       (no network, no delay)
   │        no  → go to stage 2
   │
   ▼
stage 2 (suspend, off the binder thread, budgeted at 1,500 ms)
   ├── Room: phone_lookup_cache, entry younger than 30 days?
   │        hit  → 0 credits, no network, ~1 ms
   ├── BoltScraperClient.validate(e164, country)         1,000 ms hard cap
   │        null → let the call ring (fail-safe)
   └── LineTypePolicy.evaluate(line, settings)            pure, unit-tested
            null      → let the call ring
            a verdict → respondToCall(that verdict)
   ▼
respondToCall happens exactly once, guarded by an AtomicBoolean
```

Trusted callers — a saved contact, an allowlisted number, or a call whose
STIR/SHAKEN attestation passed — skip stage 2 entirely. A line-type switch can
therefore never turn a contact into a rejected call, and their numbers are never
sent anywhere.

Why it is safe:

* **Cache first.** A number seen in the last 30 days never costs a credit and never
  touches the network — the second call from the same unknown number is instant.
* **Two independent timeouts.** OkHttp caps connect/read/write/call at 1,000 ms and
  retries are disabled; `withTimeoutOrNull(1_500)` caps the whole step. Even a
  pathological DNS lookup cannot exceed the outer budget.
* **Fail-safe direction is "ring".** Every error path — timeout, offline,
  non-2xx, malformed JSON, missing API key — collapses to `null`, and `null` means
  the call keeps the verdict stage 1 gave it.
* **Single answer.** Stage 1 does not respond when stage 2 will run, and stage 2
  responds under an `AtomicBoolean`, so a cache-hit race cannot double-answer.
* **Switches beat the slider.** `blockVoipCalls` / `blockTollFreeCalls` /
  `blockInvalidNumbers` are explicit opt-ins, so they bypass the sensitivity
  threshold instead of being silently raised by it.

Costs, stated plainly: a *first-seen* number can take up to ~1.5 s longer to ring
than before (well inside the 5 s platform budget, but noticeable on a slow network),
and each uncached lookup sends the number to Bolt Scraper and costs 0.1 credit
against 10,000 free checks per 30-day period.

## Adding a cloud tier — the deferred variant

Phase X uses the cloud only for *line type* on calls that were going to ring anyway.
A full reputation feed is still deliberately off the critical path:

```
onScreenCall:
    verdict = SpamEngine.evaluate(local)        // always answer from this
    respondToCall(verdict)

    enqueueLookup(number)                        // afterwards, off the call path
    → if the cloud says "definitely spam", cache it locally
    → the *next* call from that number is blocked by tier 2, instantly
```

If you add a reputation feed later, keep that shape: the answer for *this* call is
always local.

## Threading rules

* `onScreenCall` runs on a system binder thread. Everything it touches must already
  be in memory — except the Phase X stage-2 lookup, which is `suspend`, hops to
  `Dispatchers.IO`, and is bounded by an explicit timeout.
* `CallLogStore` mutates under `@Synchronized`; the service writes from
  `backgroundExecutor`, the UI reads a `StateFlow`.
* `ContactsResolver` caches `ConcurrentHashMap<String, Boolean>` and clears itself
  when contact permission changes.

## Testing strategy

* `engine/` is pure, so `SpamEngineTest` (21 cases), `PhoneNumberTest` (15 cases) and
  `LineTypePolicyTest` (cloud switches + parser) run as plain JVM unit tests — no
  emulator, no Robolectric.
* `verify_project.py` also enforces the Phase X invariants statically: the 1,000 ms
  timeout cap, the 30-day TTL, the switch defaults, the `INTERNET` permission, the
  fail-safe `?: return null` paths, and that no `bs_...` key is committed.
* `android/tools/engine_model.py` re-derives those 21 expectations from the constants
  in `SpamEngine.kt`, so a weight change that breaks a documented behaviour is
  caught without compiling anything.
* Manual device tests that still need a human: dual SIM, airplane mode, a real
  contact calling, voicemail fallback, and an OEM that restricts the role.
