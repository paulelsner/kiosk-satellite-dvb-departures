# Changelog

All notable changes to this project are documented here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/).

## [1.1.0] — Unreleased

### Added

- **Per-card configuration.** Each card instance picks its own station: add the card twice, set a
  different `Stop ID` on each, and two cards show two different stations side by side. The per-card
  settings (`Stop ID`, `Show platform (Steig)`, `Minimum minutes`, `Max departures`) live on the card
  instead of the plugin, which polls the stops the cards actually name.
- **Text-scale support.** Every text on the card (names, directions, line numbers, pills, minutes,
  footers) now follows the dashboard's text metrics, so the Text scale under Settings > Native
  Dashboards — and the card's own scale — grow the card like any built-in card. Layout sizes stay fixed.
- **Headless render harness** (`tools/render/dvb_render_test.dart`): renders the card through the app's
  own `DashboardCardView` to a PNG, with `--update-goldens` regenerating the goldens used for the
  README screenshot. Documented in the README.

### Changed

- **Single nested `schedule` card-data channel.** The plugin publishes one map per refresh —
  the plugin's default stop plus a `stops` entry per polled station — instead of a channel per stop.
  The card reads its own stop from the map (falling back to the default stop), and two cards always
  render in lockstep because one atomic publish replaces the whole map.
- **Card redesign**, closer to the live DVB departures sign: a StVO-style green `H` badge before the
  station name, the Steig column, the tram pill (red rectangle) distinguished from every other vehicle
  class (circle) in the official fill colors, white line numbers and directions, gold `#FDC400`
  minutes, dimmed cancelled rows and the gold bottom band with the updated time and the `DVB` mark.
- **Plugin settings** reduced to `Default stop ID` and `Refresh interval` — per-card settings take over
  station choice, the minimum-minutes filter and the row count.
- **Plugin icon** is the real MDI `train` glyph, drawn on the gold `#FDC400` field over the
  `#1D2027` rounded rect.

### Fixed

- **Card showing an empty state after an update or restart.** The first tick polled a stale
  constant default stop instead of the configured one, so the published map didn't include the card's
  stop; and the tick's reschedule cancelled the immediate re-publish the settings callback had queued.
  The stops are now initialized from the configured default, stale ticks are prevented by a
  generation counter, the first tick runs only once the card settings are known, and the settings
  callback reschedules an immediate tick when the stops change.
- **`ScheduleNext` interval** — the re-fetch interval was derived in milliseconds and scheduled in
  seconds, so refreshes arrived ~80 minutes apart instead of 5–300 seconds.
- **Card settings re-read** after a plugin starts and when card settings change, so the plugin
  follows the dashboard instead of driving off a one-shot read at startup.
- The card refreshes **immediately** when a card's settings change, not on the next interval.
- Unexpected tick failures are logged instead of silently swallowed.
