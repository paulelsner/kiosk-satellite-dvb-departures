# Kiosk Satellite DVB Departures

A native dashboard card for [Kiosk Satellite](https://github.com/jxlarrea/kiosk-satellite) that shows the next
departures of a DVB / VVO station — drawn entirely by the native dashboard, no Lovelace card required.

It is the Kiosk Satellite counterpart of the
[dvb-home-assistant](https://github.com/mr-woodapple/dvb-home-assistant) Home Assistant card: the same official
VVO API (`webapi.vvo-online.de/dm`), the same station data, but rendered natively.

![The Next Departures card on a kiosk dashboard](Screenshot.png)

_Rendered headlessly through the app's own `DashboardCardView` at the size the harness uses (660 × 560 px) — the same
`flutter test` loop as the golden images in `tools/render/`. Regenerate it with the Flutter section below._

## What it does

- Shows the next departures of the configured station (up to `maxDepartures`, default 6): line, direction and
  the minutes until departure — live ones first, in time order. Delayed lines show a small orange `+N Min`.
  The platform column ("Steig") is shown when the API provides it and the `showPlatform` setting is on (default).
- **Every card picks its own station.** Add the card twice and give each instance a different **Stop ID** —
  one kiosk can show Hauptbahnhof and Postplatz side by side. The plugin polls every stop its cards ask for.
- **Cancelled departures are not hidden** — they appear dimmed with a "Cancelled" chip, at the bottom, keeping
  the live departures first.
- **Departures leaving in fewer than `minMinutes` minutes are skipped** — set it to how long you need to reach
  the station (e.g. 5) and the card shows only the departures worth going for. 0 shows every departure.
- Refreshes at the time the API proposes in its `ExpirationTime` (5 seconds minimum, 5 minutes maximum). When
  the API offers no expiration time, the configured `refreshInterval` (default 60 seconds) is used instead.
- Delays and minutes come from `RealTime` where the API provides one, and from `ScheduledTime` otherwise.

### Where it sends data

The plugin makes a single read-only request per refresh and per stop to the official DVB / VVO departure API
(`webapi.vvo-online.de/dm`) and sends nothing anywhere else — no accounts, no analytics, no telemetry. The only
data sent is the Stop IDs your cards are set to.

Each refresh publishes one `schedule` channel to the dashboard: a small nested map of every polled stop,
keyed by Stop ID (plus the plugin's default Stop ID as the fallback). Every card reads the entry for its own
`Stop ID` and falls back to the default stop when that entry is missing — one atomic publish per refresh,
which is why two cards set to two different stations always render in lockstep.

Only the stops the cards name are polled — a card set to a stop drives that card, and a wrong Stop ID fails
that card instead of silently rendering another station. The plugin's default stop is polled only when the plugin
cannot read the cards' settings at all (an older Kiosk Satellite build).

## Requirements

- Kiosk Satellite **2026.12.3** or newer.
- A station with departures in the DVB / VVO registry.

## Layout

The card's font sizes are derived from the dashboard's text metrics (`size.name`, `size.state`, …), so the
**Text scale** under Settings > Native Dashboards — and the card's own text scale — grow the card's text exactly as
they would any built-in card. "Layout" sizes (padding, borders, radius, icon sizes) stay fixed.

## Settings

The card's settings live on **each card instance** (open the card's settings on the dashboard), so two cards can
show two different stations. The plugin keeps two settings of its own.

### Card settings (per instance)

| Key | Default | Range | Meaning |
| --- | --- | --- | --- |
| `Stop ID` | empty | text | The stop ID of the station this card shows, e.g. 33000028 for Hauptbahnhof. Leave empty to use the plugin's default stop |
| `Show platform (Steig)` | `true` | on/off | Show the platform column next to the direction. Turn it off if the platform details are not needed |
| `Minimum minutes` | `0` | 0–60 min | Hide departures leaving in fewer than this many minutes. 0 shows them all; otherwise set it to how long you need to reach the station |
| `Max departures` | `6` | 1–20 | How many departures the card shows (live ones first, cancelled ones last). 6 fits the default 12×6 card; more rows need a taller card |

### Plugin settings

| Key | Default | Range | Meaning |
| --- | --- | --- | --- |
| `Default stop ID` | `33000037` | text | The stop a card shows when it does not set its own. The plugin polls it only when no card names a stop — cards set to a stop drive the requests |
| `Refresh interval` | `60` | 15–300 seconds | Fallback refresh interval when the API offers no expiration time |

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
4. Open **DVB Departures** and turn it on.
5. In a dashboard, choose **Add card** and select **Next Departures**, then set its **Stop ID** (see below).
   Add the card again for a second station.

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
3. Enter the number in the **Stop ID** setting of the card (or of the plugin, for the default stop).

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
- The plugin architecture: `DvbDeparturesPlugin` fetches the VVO station data and publishes it as card data.
  The mapping is a pure function (`buildSchedule`) so it can be unit-tested on the JVM — keep it free of
  `org.json`, `HttpURLConnection` and the Kiosk Satellite host.

### Rendering the card locally (Flutter golden test)

The card is drawn by the Kiosk Satellite app itself, so the only way to see it exactly as a device does is to
run the app's renderer. No emulator needed — a widget test renders the template headlessly to a PNG:

1. Install Flutter (the app needs Dart SDK ≥ 3.12; 3.50.3 works):

   ```sh
   curl -L -o /tmp/flutter.tar.xz \
     https://storage.googleapis.com/flutter_infra_release/releases/stable/linux/flutter_linux_3.50.3-stable.tar.xz
   tar xf /tmp/flutter.tar.xz -C ~
   export PATH=~/flutter/bin:$PATH
   flutter --version
   ```

2. Get the app source and its assets:

   ```sh
   gh repo clone jxlarrea/kiosk-satellite /tmp/kiosk-satellite
   cd /tmp/kiosk-satellite/app
   flutter pub get
   npm install && npm run build     # builds assets/remote-ui, which pubspec.yaml requires
   ```

3. Copy the bundled harness into the app and run it (it loads this repository's manifest and card
   template, seeds `pluginCardData` with a fake schedule and renders two card instances — one per station —
   through `DashboardCardView`):

   ```sh
   cp tools/render/dvb_render_test.dart /tmp/kiosk-satellite/app/test/
   cd /tmp/kiosk-satellite/app
   flutter test test/dvb_render_test.dart --update-goldens
   # → test/goldens/dvb-departures.png, test/goldens/dvb-departures-postplatz.png
   #   and test/goldens/icon.png (the plugin icon, 256 × 256)
   ```

   The harness reads this repository from `/home/paul/Git/kiosk-satellite-dvb-departures`; pass
   `--dart-define=DVB_PLUGIN_ROOT=/path/to/this/repo` when it lives elsewhere.

   Re-run it after every change to `assets/cards/next-departures.json` — the PNGs show exactly what a device
   draws. Keep the harness in sync when the card's data shape changes. The `icon.png` golden is the plugin's
   `assets/icon.png` — regenerate it with the same command and copy it over (`cp test/goldens/icon.png
   assets/icon.png`).

Layout gotchas the renderer has (read from `app/lib/ui/native_dashboard/template_view.dart`):

- `row` and `column` blocks **ignore `padding` and `margin`** — put them on a `box` wrapper.
- A `box` with `height` but no `width` is zero-width unless its parent column stretches
  (`"align": "stretch"`); hairlines need that.
- `flex` children become `Expanded`; a `spacer` without `size` becomes `Spacer()`.
- `text` blocks default to `max_lines: 1` with an ellipsis; their `margin` is ignored too.
- Expression values cannot contain `{}` map literals.
- A `box`'s `align` only accepts the nine positions (`center`, `right`, `bottom-right`, …);
  `end`/`start` silently do nothing there (`end` is valid on `row`/`column` cross axes only).
- Gaps are inserted between *all* children, including `visible: false` ones — never switch
  between two sibling variants with `visible`; give one block an expression instead.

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
