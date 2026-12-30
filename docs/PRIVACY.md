# Privacy

Short version: **QuietShield makes no network requests at all.** The app has no
`INTERNET` permission, no HTTP client, no analytics and no crash reporter. Every
decision is made on the phone it runs on.

## Permissions

| Permission | Why | If you deny it |
| --- | --- | --- |
| `ROLE_CALL_SCREENING` (a role, not a permission) | The only way Android lets an app see a call before it rings | Nothing is screened; the app says so on the dashboard |
| `READ_CONTACTS` | Lets saved contacts ring no matter what the score says | Spam filtering still works; contacts are treated as unknown numbers |
| `POST_NOTIFICATIONS` | Posts the silent "spam blocked" summary (Android's own missed-call alert is suppressed for rejected calls) | Calls are still blocked; you only see them in the in-app log |

Not requested, on purpose: `READ_CALL_LOG`, `READ_PHONE_STATE`, `ANSWER_PHONE_CALLS`,
`INTERNET`, location, SMS.

## What is stored on the device

| Data | Where | Retention |
| --- | --- | --- |
| Settings (action, threshold, filters, quiet hours, your own number) | `SharedPreferences` `quietshield_settings` | Until reset |
| Personal blocklist / allowlist | same file | Until you remove the number or reset |
| Screening log: number, verdict, score, reason codes, timestamp, screening latency | `SharedPreferences` `quietshield_log` | Last 200 entries, smallest-first eviction; "Clear screening log" in Settings deletes it |

All of it is excluded from cloud backup and device transfer
(`android:allowBackup="false"` and `res/xml/data_extraction_rules.xml`), so the log
does not follow you to a new phone.

## What is never collected

* Your contact list — contacts are queried one number at a time via
  `ContactsContract.PhoneLookup` and the boolean result is cached in memory.
* Your call history — the app keeps its own log and never reads the system one.
* Any identifier: no advertising ID, no device ID, no account.
* Any number, ever, transmitted anywhere. There is no code path that could.

## Third parties

None. No SDKs beyond AndroidX and Jetpack Compose, which are libraries, not services.

## Data deletion

Settings → **Clear screening log** removes every stored call. Settings → **Reset**
removes settings, both lists and the log. Uninstalling the app removes everything;
the Caller ID & spam role is released by Android when the app is removed.

## Store-listing summary (copy/paste)

> QuietShield decides whether an incoming call is spam on your device and hangs up
> spam before your phone rings. It uses the Caller ID & spam role, which Android
> requires for call screening, and optionally your contacts so saved numbers always
> get through. Phone numbers are matched on-device; the app has no internet
> permission and never uploads numbers, contacts or call history. The screening log
> stays on your phone and can be cleared at any time.
