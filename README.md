# Kiosk Satellite DVB Departures

A native dashboard card for [Kiosk Satellite](https://github.com/jxlarrea/kiosk-satellite) that shows the next
departures of a DVB / VVO station — drawn entirely by the native dashboard, no Lovelace card required.

It is the Kiosk Satellite counterpart of the
[dvb-home-assistant](https://github.com/mr-woodapple/dvb-home-assistant) Home Assistant card: the same official
VVO API (`webapi.vvo-online.de/dm`), the same station data, but rendered natively.

![The Next Departures card on a kiosk dashboard](Screenshot.png)

## What it does

- Shows the next departures of the configured station (up to `maxDepartures`, default 6): line, direction and
  the minutes until departure — live ones first, in time order. Delayed lines show a small orange `+N Min`.
- **Cancelled departures are not hidden** — they appear dimmed with a "Cancelled" chip, at the bottom, keeping
  the live departures first.
- **Departures leaving in fewer than `minMinutes` minutes are skipped** — set it to how long you need to reach
  the station (e.g. 5) and the card shows only the departures worth going for. 0 shows every departure.
- Refreshes at the time the API proposes in its `ExpirationTime` (5 seconds minimum, 5 minutes maximum). When
  the API offers no expiration time, the configured `refreshInterval` (default 60 seconds) is used instead.
- Delays and minutes come from `RealTime` where the API provides one, and from `ScheduledTime` otherwise.

### Where it sends data

The plugin makes a single read-only request per refresh to the official DVB / VVO departure API
(`webapi.vvo-online.de/dm`) and sends nothing anywhere else — no accounts, no analytics, no telemetry. The only
data sent is your configured Stop ID.

## Requirements

- Kiosk Satellite **2026.12.3** or newer.
- A station with departures in the DVB / VVO registry.

## Settings

| Key | Default | Range | Meaning |
| --- | --- | --- | --- |
| `stopId` | `33000037` | text | The stop ID of the station, e.g. 33000037 for Dresden Postplatz |
| `minMinutes` | `0` | 0–60 min | Hide departures leaving in fewer than this many minutes. 0 shows them all; otherwise set it to how long you need to reach the station |
| `maxDepartures` | `6` | 1–20 | How many departures the card shows (live ones first, cancelled ones last). 6 fits the default 12×6 card; more rows need a taller card |
| `refreshInterval` | `60` | 15–300 seconds | Fallback refresh interval when the API offers no expiration time |

## Installation

### Community Plugins (Recommended)

DVB Departures is listed in [Community Plugins](https://kiosksatellite.com/plugins/). Use the button below to
open it in your Kiosk Satellite and install it.

[![Install in Kiosk Satellite](https://kiosksatellite.com/img/badges/plugin-add.svg)](https://kiosksatellite.com/redirect/plugin/?repository=paulelsner/kiosk-satellite-dvb-departures)

Or search for `DVB Departures` in **Settings > Plugin Manager > Browse plugins** in Kiosk Satellite.

### From a release (manual)

1. Open the [releases page](../../releases) and download the latest
   `dvb-departures-*.zip` (plus its `.zip.sha256`).
2. On the kiosk, open **Plugin Manager**, switch to **Developer Tools** and install the ZIP.
3. Turn on **Enable Plugins**, then turn on **DVB Departures**.
4. Open **DVB Departures** and set the **Stop ID** of your station (see below).
5. In a dashboard, choose **Add card** and select **Next Departures**.

### From source

```sh
git clone https://github.com/paulelsner/kiosk-satellite-dvb-departures.git
cd kiosk-satellite-dvb-departures
python3 tools/test.py      # tests
python3 tools/build.py     # builds dist/dvb-departures-*.zip
```

Then install the ZIP as in the manual path above. Building needs Python 3, a JDK 17+ and an Android SDK with build-tools
(`platforms;android-35`, `build-tools;35.0.0`).

## How to find your station's stop ID

1. Open <https://webapi.vvo-online.de/tr/pointfinder?format=JSON&stopsOnly=True&query=Hauptbahnhof>
   — replace `Hauptbahnhof` with the name of your station.
2. The answer is JSON; in each result the number after `"id":` is your stop ID (for Dresden Hauptbahnhof it is
   `33000028`; Dresden Postplatz is `33000037`, the default).
3. Enter the number in the **Stop ID** setting of the plugin.

## How to update

1. Install a newer release ZIP as described above.
2. Kiosk Satellite asks you to confirm overwriting the installed plugin — confirm.

## How to uninstall

1. In **Plugin Manager**, switch to **Developer Tools** and remove **DVB Departures**.
2. Delete the **Next Departures** card from your dashboards.

## Development

```sh
python3 tools/test.py
python3 tools/build.py           # produces dist/dvb-departures-<version>.zip
```

- `tools/test.py` runs the JVM unit tests for the data mapping plus the manifest/assets checks.
- `tools/build.py` validates the manifest, compiles the plugin, verifies the ZIP contents and produces the
  checksum file.
- `sdk/` is a vendored copy of the Kiosk Satellite SDK — do not edit it. It is a compile-time dependency: the
  SDK classes never ship inside the ZIP (the app supplies them at runtime), and the manifest's `apiVersion` /
  `minAppVersion` carry the versioning. To check that the vendored SDK matches an application checkout, run
  `python3 tools/check-sdk.py /path/to/kiosk-satellite`. If Kiosk Satellite adds SDK methods later, re-copy
  `sdk/src/me/jxl/kiosk/plugins/*.java` from the current template and re-run the check and tests.
- The plugin architecture: `DvbDeparturesPlugin` fetches the VVO station data and publishes it as card data. The
  mapping is a pure function (`buildSchedule`) so it can be unit-tested on the JVM — keep it free of `org.json`,
  `HttpURLConnection` and the Kiosk Satellite host.

## How to release

Releases are built and published by the GitHub Actions workflow in `.github/workflows/release.yml` —
the version is calculated automatically:

1. Push your changes to `main` (with a PR if the team requires one).
2. In the GitHub UI open **Actions → Release → Run workflow** and choose the bump: `patch` (default),
   `minor` or `major`.
3. The workflow derives the next semantic version from the most recent release tag, then tests, builds and
   publishes a release named `vX.Y.Z` with the ZIP, its checksum and the manifest attached.

The release version is never edited in the manifest by hand: the workflow builds the package with the
calculated version. `kiosk-satellite-plugin.json` keeps `1.0.0` as the fallback for a plain local build —
just run `tools/build.py` as usual.

## Credits

- Data source: DVB / VVO departure API (`webapi.vvo-online.de`).
- This plugin mirrors the [dvb-home-assistant](https://github.com/mr-woodapple/dvb-home-assistant)
  Lovelace card, adapted to the native Kiosk Satellite dashboard.

## License

Apache-2.0 — see [LICENSE](LICENSE).
