# QuotaTrail

QuotaTrail is a small Android app that keeps Claude and Codex usage limits visible.

[![Android 12+](https://img.shields.io/badge/Android-12%2B-3DDC84?logo=android&logoColor=white)](https://developer.android.com/about/versions/12)
[![License: MIT](https://img.shields.io/badge/License-MIT-black.svg)](LICENSE)

It reads provider-hosted usage endpoints and keeps the result on the device. The same
account data is available in the app, an optional home-screen widget, and an ongoing notification.

## Screenshots

| Claude | Codex | Accounts | Widget |
| :---: | :---: | :---: | :---: |
| <img src="docs/screenshots/home-light.png" width="180" alt="QuotaTrail Claude dashboard in light mode" /> | <img src="docs/screenshots/home-codex-light.png" width="180" alt="QuotaTrail Codex dashboard in light mode" /> | <img src="docs/screenshots/accounts-light.png" width="180" alt="QuotaTrail accounts screen in light mode" /> | <img src="docs/screenshots/widget-phone.jpg" width="180" alt="QuotaTrail widget on an Android home screen" /> |

<details>
<summary>Dark mode</summary>

<p align="center">
  <img src="docs/screenshots/home-dark.png" width="210" alt="QuotaTrail Claude dashboard in dark mode" />
  <img src="docs/screenshots/home-codex-dark.png" width="210" alt="QuotaTrail Codex dashboard in dark mode" />
  <img src="docs/screenshots/accounts-dark.png" width="210" alt="QuotaTrail accounts screen in dark mode" />
</p>
</details>

<p align="center"><sub>App previews use sample data; the widget photo contains no account identifiers.</sub></p>

## Features

- Claude and Codex accounts, with multiple accounts per service.
- 5-hour and 7-day remaining quota, reset times, and refresh status.
- A history chart for both quota windows, with 1-, 3-, and 7-day ranges.
- Up to eight independently configured widget slots.
- One-tap refresh for the app, widget, and ongoing notification.
- Local encrypted session storage and re-login detection.

## Connections

| Service | Sign-in |
| --- | --- |
| Claude | OAuth in the browser; paste the one-time authorization code into the app |
| Codex | Device-code authorization in the browser |

QuotaTrail is an unofficial integration, not an approved third-party API client. Provider changes
can interrupt sign-in or usage retrieval. It does not send prompts or run model requests.

## Refresh and history

Background refresh runs on Android's scheduler at intervals of 15 minutes or longer. Battery
restrictions, offline periods, and system load can delay it. A widget tap first queues a request;
the app reports when work starts and when it finishes or needs a retry. Repeated taps keep the
existing request instead of interrupting an in-progress token refresh.

History starts when an account is connected. Each successful check is stored on the device, at
most one per 20 seconds, and plotted as a point; records older than 7 days are deleted. The chart
cannot recover earlier usage and shows gaps where no check ran.

Each widget slot can select its own account and quota window. A new widget starts with two slots;
more can be added, up to eight. When more slots are configured than the widget size shows in its
regular layout, the widget switches to a compact grid of two columns: it keeps the regular text
sizes but drops the space between rows, so two rows tall fit six slots and three rows tall fit eight.
Slots fill the grid row by row, so a pair of slots (for example one account's 5-hour and weekly
windows) stays on one row.

Reset times of windows longer than a day (weekly, 7-day, monthly) change color as the reset nears,
on the widget and the Home screen: yellow under 3 days left, orange under 2 days, red under 1 day.
5-hour and daily windows always reset within a day, so they keep the default color.

Each slot shows a usage bar under its value. The fill is the share of the limit used, so a full
bar means the limit is used up. A tick marks how much of the 5-hour or 7-day window has passed:
spending at an even pace, the fill would sit at the tick. Fill past the tick turns orange.
Long-press the widget and open its settings to change the size of label, value and reset-time
text (80% to 200%) or to hide the bar.

Enable notifications in Android to use the ongoing status display and alerts. The ongoing
notification lists every connected account. The notification and widget show the name you gave an
account. Unnamed accounts of a provider with several accounts are numbered in sign-in order
(`Claude #1`, `Claude #2`). The lock-screen copy of the notification always uses the numbers.
A quota alert is sent
once per level in each quota window cycle, and no more than once an hour for the same window.
Account errors repeat at most once a day until resolved. Claude sign-ins end about four weeks after
login regardless of use; QuotaTrail warns three days ahead. Lock-screen visibility also depends on
the phone's notification and privacy settings.

## Privacy

Sessions are encrypted with Android Keystore-backed AES-GCM and remain on the device. QuotaTrail
does not provide cloud sync, ads, analytics, remote logging, or a quota proxy. Credentials, cookies,
OAuth codes, and raw provider responses are not written to logs or diagnostics.

## Install

Download the signed APK from [GitHub Releases](https://github.com/plainpacket/QuotaTrail/releases/latest).
Because the APK is distributed outside Google Play, Android may ask to scan or confirm it during
the first installation. Check that the download came from this repository before continuing.
Install updates over the existing QuotaTrail app; the signing identity is kept across releases.
QuotaTrail is an unofficial client and is not affiliated with Anthropic or OpenAI.

## Build

Use Android Studio (or the command line) with SDK 37 and JDK 21, the same as CI. The app targets Java 17 bytecode:

```bash
./gradlew :app:testDebugUnitTest
./gradlew :app:lintDebug
./gradlew :app:assembleDebug
```

The release workflow runs unit tests and lint before signing and publishing. It expects the
repository signing key. Do not commit keystores or local
credentials; see [CONTRIBUTING.md](CONTRIBUTING.md) for the project rules.

## Source

This repository is an actual fork of [KyoMio/CodexMeter](https://github.com/KyoMio/CodexMeter),
substantially reworked and maintained as QuotaTrail. The original MIT terms and attribution are
preserved in [NOTICE.md](NOTICE.md).

## License

Application code: MIT. See [LICENSE](LICENSE) and [NOTICE.md](NOTICE.md).
Bundled fonts: SIL Open Font License 1.1; see the [font notices](app/src/main/res/raw/font_licenses.txt).
