# Play Store compliance and device testing

Call screening is one of Google's most heavily reviewed permission areas. This
document lists what the app does right, what a reviewer will look for, and what has
to be tested on real hardware before release.

## Permissions policy (Google Play "Call Log and SMS" + "Sensitive permissions")

**Request the role, not the log.** QuietShield asks for `ROLE_CALL_SCREENING` via
`RoleManager` and never declares `READ_CALL_LOG`. Broad call-log access triggers the
strictest review track (a default-handler exception or an enterprise justification);
the screening role does not.

Checklist before submitting:

- [ ] `READ_CALL_LOG` is absent from `AndroidManifest.xml` (verified by
      `android/tools/verify_project.py`).
- [ ] `READ_CONTACTS` is optional at runtime — the app is fully functional when denied.
- [ ] In-app disclosure (`Settings → Privacy` and the onboarding screen) states what
      is collected, why, and that it stays on-device, *before* the system prompt appears.
- [ ] A privacy policy URL is live and matches `docs/PRIVACY.md`.
- [ ] The store listing describes call screening as the core function — this is the
      "core functionality" justification Google expects for a sensitive role.
- [ ] Data safety form: **Phone number** declared as *collected → shared with Bolt
      Scraper for app functionality, ephemeral, not linked to the user*, **only** if the
      shipped build has a `BOLTSCRAPER_API_KEY`. Everything else is "not collected and
      not shared": no contacts, no call history, no location, no identifiers. A build
      without a key must answer "no data shared" and say so in the listing.
- [ ] If cloud lookup ships enabled, `INTERNET` is justified in the manifest as the
      Phase X line-type lookup, and `docs/PRIVACY.md` is linked from the listing.
- [ ] Prominent disclosure uses plain language and is not buried in settings only.

## Reviewer demo notes

Give the reviewer a path that works without a second phone:

1. Open **Lookup**, enter `+91 80452 19201` → 96/100, *Loan Scam*, "would be hung up".
2. Enter `+91 98765 43210` → "would ring normally".
3. On **Rules**, switch to *Silence & Send to Voicemail* and re-run the first lookup
   → verdict changes without any network request.

## Device test matrix

| Case | Expected |
| --- | --- |
| Call from a saved contact | Rings normally, logged as *Allowed Contact* with latency |
| Call from a blocklisted number | Hung up before the first ring, system call log still shows it |
| Call from a bundled database number | Hung up, caller report shows score and report count |
| Unknown number, default settings | Rings (score is below threshold) — no false positives |
| Same unknown number calls twice within 3 minutes | Second call rings (repeat-caller passthrough) |
| Unknown number, sensitivity set to Low (50%) | Rings or is silenced according to its score |
| Emergency number (112 / 911) | Never screened, always connects |
| Short service code (e.g. 4-digit bank code) | Never screened |
| Withdrawn contact permission | Everything still works, contacts fall back to unknown |
| Dual SIM | Both SIMs are screened; the call log shows both |
| Airplane mode / no network | Identical behaviour — the engine never uses the network |
| After reboot | Role persists; screening resumes without opening the app |
| WhatsApp / Signal call | Not screened (documented limitation, not a bug) |
| OEMs known to restrict the role | App detects it and shows the "role unavailable" explanation instead of failing silently |
| Voicemail fallback in *Silence* mode | Caller reaches voicemail, phone stays silent |
| **Phase X** — unknown number, then the same number 1 minute later | First call may wait up to ~1.5 s for a lookup; the second is instant and the cache counter does not move |
| **Phase X** — airplane mode, unknown number | Rings within 1 s (the lookup fails and the call is allowed) |
| **Phase X** — known toll-free number, "Block Toll-Free" on | Hung up before the first ring; the report shows *Toll-free* and the carrier |
| **Phase X** — VOIP number, "Block VoIP" off | Rings normally; the report still shows *VOIP* and the carrier |
| **Phase X** — build without `BOLTSCRAPER_API_KEY` | Settings shows "No API key in this build"; no network request is made |
| **Phase X** — 200 cached lookups | Credit counter reads 20.0 credits; nothing exceeds the 10,000 free checks |

## Release checklist

- [ ] `./gradlew :app:testDebugUnitTest` green (engine, number parsing, `LineTypePolicy`).
- [ ] `./verify.sh` green (resources, packages, vectors, prototype parity).
- [ ] Version bumped in `app/build.gradle.kts` and `SettingsScreen.kt` (`APP_VERSION`).
- [ ] Proguard/R8 enabled and a release build smoke-tested on a physical device.
- [ ] Signed with an upload key (never commit the keystore — `.gitignore` covers it).
- [ ] `local.properties` has the real key, is **not** in `git status`, and the release
      build's `BuildConfig.BOLTSCRAPER_API_KEY` points at a key you are willing to
      rotate — see "What leaves the device" in `docs/PRIVACY.md` for why.
- [ ] Store listing screenshots come from a real device, not the prototype.
