# Architecture

## The constraint everything follows from

`CallScreeningService.onScreenCall()` must call `respondToCall()` or Android gives
up and handles the call itself. The platform budget is 5 seconds; in practice you
want an answer in **well under 150 ms** so no ringtone ever starts. That rules out
network calls on the decision path and rules out anything that can block on disk.

So the design is: **decide from memory, in microseconds; do the slow things
afterwards on a background thread.**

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

## Adding a cloud tier — safely

A reputation API can improve recall, but it must never sit on the critical path.
The pattern that keeps the latency promise:

```
onScreenCall:
    verdict = SpamEngine.evaluate(local)        // always answer from this
    respondToCall(verdict)

    enqueueLookup(number)                        // afterwards, off the call path
    → if the cloud says "definitely spam", cache it locally
    → the *next* call from that number is blocked by tier 2, instantly
```

A first-ever call from an unknown number therefore rings; a second one does not.
That is the only way to accept network latency without ever dropping a real call or
blowing the 5 second budget.

## Threading rules

* `onScreenCall` runs on a system binder thread. Everything it touches must already
  be in memory.
* `CallLogStore` mutates under `@Synchronized`; the service writes from
  `backgroundExecutor`, the UI reads a `StateFlow`.
* `ContactsResolver` caches `ConcurrentHashMap<String, Boolean>` and clears itself
  when contact permission changes.

## Testing strategy

* `engine/` is pure, so `SpamEngineTest` (21 cases) and `PhoneNumberTest` (15 cases)
  run as plain JVM unit tests — no emulator, no Robolectric.
* `android/tools/engine_model.py` re-derives those 21 expectations from the constants
  in `SpamEngine.kt`, so a weight change that breaks a documented behaviour is
  caught without compiling anything.
* Manual device tests that still need a human: dual SIM, airplane mode, a real
  contact calling, voicemail fallback, and an OEM that restricts the role.
