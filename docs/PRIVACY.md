# Privacy

Short version: **every decision is made on your phone, and the app makes no network
requests unless a build is explicitly configured with a Bolt Scraper API key.** There
is no analytics, no crash reporter and no advertising SDK.

The `INTERNET` permission exists for one optional feature (Phase X): asking a line-type
database whether an unknown number is a VOIP, toll-free or invalid line. Without a key
baked in at build time — which is the default for the code in this repository — the
client reports itself unconfigured and **no request is ever made**.

## Permissions

| Permission | Why | If you deny it |
| --- | --- | --- |
| `ROLE_CALL_SCREENING` (a role, not a permission) | The only way Android lets an app see a call before it rings | Nothing is screened; the app says so on the dashboard |
| `READ_CONTACTS` | Lets saved contacts ring no matter what the score says | Spam filtering still works; contacts are treated as unknown numbers |
| `POST_NOTIFICATIONS` | Posts the silent "spam blocked" summary (Android's own missed-call alert is suppressed for rejected calls) | Calls are still blocked; you only see them in the in-app log |
| `INTERNET` | Phase X line-type lookup for calls that would otherwise ring | Screening is unchanged and fully offline; the cloud switches do nothing |

Not requested, on purpose: `READ_CALL_LOG`, `READ_PHONE_STATE`, `ANSWER_PHONE_CALLS`,
location, SMS, and anything that would expose your contact book in bulk.

## What is stored on the device

| Data | Where | Retention |
| --- | --- | --- |
| Settings (action, threshold, filters, quiet hours, your own number) | `SharedPreferences` `quietshield_settings` | Until reset |
| Personal blocklist / allowlist | same file | Until you remove the number or reset |
| Screening log: number, verdict, score, reason codes, line type, carrier, timestamp, screening latency | `SharedPreferences` `quietshield_log` | Last 200 entries, smallest-first eviction; "Clear screening log" in Settings deletes it |
| Line-type answers | SQLite (`Room`) `quietshield.db`, table `phone_lookup_cache` | 30 days, then evicted on the next lookup |
| Monthly lookup counter | `DataStore` `cloud_credits` | Rolling 30-day window; one integer |

All of it is excluded from cloud backup and device transfer
(`android:allowBackup="false"` and `res/xml/data_extraction_rules.xml`), so the log
does not follow you to a new phone.

## What is never collected

* Your contact list — contacts are queried one number at a time via
  `ContactsContract.PhoneLookup` and the boolean result is cached in memory.
* Your call history — the app keeps its own log and never reads the system one.
* Any identifier: no advertising ID, no device ID, no account.
* Your contact list contents, your screen state, your location, or any identifier.

## What leaves the device (Phase X, opt-in)

Only when all three are true — a key was compiled in, **Bolt Scraper lookups** is on,
and the number is not already in the 30-day cache — one HTTPS `POST` carries:

| Sent | Not sent |
| --- | --- |
| The caller's number in E.164 form (`+919876543210`) | Your name, contacts, call log, device ID or location |
| The two-letter country code inferred from the number (`IN`) | Anything about the call itself (verdict, duration, time) |
| The `Authorization` header with the build's API key | — |

The response is cached locally for 30 days, so the same number is never sent twice
within that window. Turning the master switch off, or running a build without a key,
removes this code path entirely.

Honest limitations: a key compiled into an APK can be extracted from it. Treat it as
rate-limitable, not secret, and put a proxy in front of it for a public release
(`BOLTSCRAPER_ENDPOINT` in `local.properties` exists for exactly that).

## Third parties

Bolt Scraper (`boltscraper.com`), only for the optional Phase X lookup described
above. No other SDKs beyond AndroidX, Jetpack Compose and OkHttp, which are libraries,
not services.

## Data deletion

Settings → **Clear screening log** removes every stored call. Settings → **Reset**
removes settings, both lists and the log. The line-type cache and the lookup counter
go away on uninstall (they are ordinary app data, not backed up). Uninstalling the app removes everything;
the Caller ID & spam role is released by Android when the app is removed.

## Store-listing summary (copy/paste)

> QuietShield decides whether an incoming call is spam on your device and hangs up
> spam before your phone rings. It uses the Caller ID & spam role, which Android
> requires for call screening, and optionally your contacts so saved numbers always
> get through. Numbers are matched on-device against a bundled database. An optional
> cloud lookup can ask a line-type database whether an unknown number is a VOIP,
> toll-free or invalid line; it is off unless the build is configured with an API key,
> it sends only the caller's number, it is cached for 30 days, and every failure lets
> the call ring. Contacts and call history never leave the device, and the screening
> log stays on your phone and can be cleared at any time.
