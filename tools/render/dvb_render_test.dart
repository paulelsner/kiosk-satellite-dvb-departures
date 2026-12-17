// Renders the DVB Departures plugin card from the plugin repository with
// the real Kiosk Satellite renderer, headlessly, as a golden PNG:
//
//   cd /tmp/kiosk-satellite/app
//   flutter test test/dvb_render_test.dart --update-goldens
//
// The image lands in test/goldens/dvb-departures.png and shows exactly what
// a Kiosk Satellite device draws — no emulator, no device needed.
import 'dart:convert';
import 'dart:io';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:kiosk_satellite/core/command_registry.dart';
import 'package:kiosk_satellite/core/event_bus.dart';
import 'package:kiosk_satellite/core/logging.dart';
import 'package:kiosk_satellite/managers/native_dashboards/dashboard_model.dart';
import 'package:kiosk_satellite/managers/native_dashboards/dashboard_socket.dart';
import 'package:kiosk_satellite/managers/native_dashboards/native_dashboard_manager.dart';
import 'package:kiosk_satellite/managers/native_dashboards/plugin_cards.dart';
import 'package:kiosk_satellite/ui/native_dashboard/dashboard_cards.dart';
import 'package:kiosk_satellite/ui/native_dashboard/dashboard_layout.dart';
import 'package:kiosk_satellite/ui/native_dashboard/dashboard_theme.dart';
import 'package:kiosk_satellite/ui/theme.dart';
import 'package:flutter/rendering.dart';
import 'package:kiosk_satellite/ui/mdi_icon.dart';
import 'package:kiosk_satellite/ui/native_dashboard/template_view.dart';

/// This repository. Override with DVB_PLUGIN_ROOT when it lives elsewhere.
const _pluginRoot = String.fromEnvironment(
  'DVB_PLUGIN_ROOT',
  defaultValue: '/home/paul/Git/kiosk-satellite-dvb-departures',
);

class _FakeSocket extends DashboardHaSocket {
  _FakeSocket(Logger log)
    : super(baseUrl: () => '', token: () => '', log: log, onEntities: (_) {});
}

Map<String, Object?> _departure(
  String line,
  String direction,
  String mode,
  int minutes, {
  int delayed = 0,
  String? platform,
  bool cancelled = false,
}) {
  final bool circle = !mode.toLowerCase().startsWith('tram');
  String label = mode;
  String color = '#464a56';
  if (mode.toLowerCase().startsWith('tram')) {
    label = 'Tram';
    color = '#DD0B2F';
  } else if (mode == 'CityBus' || mode == 'Bus') {
    label = 'BUS';
    color = '#005E79';
  } else if (mode == 'PlusBus') {
    label = '+BUS';
    color = '#A31977';
  } else if (mode.toLowerCase().startsWith('metropolitan')) {
    label = 'S';
    color = '#009551';
  } else if (mode.toLowerCase().startsWith('train')) {
    label = 'Train';
    color = '#00A15E';
  }
  return {
    'line': line,
    'direction': direction,
    'mode': mode,
    'pillLabel': label,
    'pillColor': color,
    'pillCircle': circle,
    if (platform != null) 'platform': platform,
    'time': 0,
    'minutes': minutes,
    'delayed': delayed,
    'cancelled': cancelled,
    'state': cancelled ? 'Cancelled' : 'InTime',
  };
}

void main() {
  late Directory dir;
  late NativeDashboardManager manager;

  setUpAll(() async {
    final font = FontLoader('Rubik')
      ..addFont(rootBundle.load('assets/fonts/Rubik.ttf'));
    await font.load();
    // Icons are path data read through rootBundle by default, which this
    // headless test does not await; read them from the filesystem instead,
    // as the app's own icon tests do.
    MdiIcons.readShard = (key) => File(key).readAsString();
  });

  setUp(() async {
    dir = await Directory.systemTemp.createTemp('dvb-render');
    final log = Logger();
    manager = NativeDashboardManager(
      EventBus(),
      CommandRegistry(log),
      log,
      baseUrl: () => '',
      token: () => '',
      language: () => 'en',
      directory: () async => dir,
      socket: _FakeSocket(log),
    );
    await manager.init();
  });

  tearDown(() async {
    MdiIcons.forget();
    await dir.delete(recursive: true);
  });

  testWidgets('draws the DVB Departures card as a golden', (tester) async {

    // Resolve the card's two icons through real I/O before the draw, so
    // the fallback glyph is never captured (as the app's own icon tests do).
    await tester.runAsync(() async {
      await MdiIcons.path('mdi:clock-outline');
      await MdiIcons.path('mdi:train');
    });

    // The real card template and manifest entry from the plugin repository.
    final manifest = jsonDecode(
      File('$_pluginRoot/kiosk-satellite-plugin.json').readAsStringSync(),
    ) as Map<String, Object?>;
    final entry = (manifest['dashboard']! as Map)['cards']![0]
        as Map<String, Object?>;
    final template = jsonDecode(
      File('$_pluginRoot/assets/${entry['template']}').readAsStringSync(),
    ) as Map<String, Object?>;
    final card = PluginCard.fromManifest(
      manifest['id']! as String,
      entry,
      template,
    )!;
    dashboardPluginCards.replaceAll({card.type: card});
    addTearDown(() => dashboardPluginCards.replaceAll(const {}));

    // What the plugin publishes after one tick: one nested channel, one entry per stop.
    pluginCardData.set(manifest['id']! as String, {
      'schedule': {
        'default': '33000037',
        'stops': {
          // The per-card stop, read by the card with stop_id 33000012.
          '33000012': {
            'name': 'Postplatz',
            'updated': '19:53',
            'departures': [
              _departure('4', 'Radebeul West', 'Tram', 2, platform: '3'),
              _departure('2', 'Gorbitz', 'Tram', 6, delayed: 3, platform: '4'),
              _departure('68', 'Goppeln', 'CityBus', 9, platform: '1'),
              _departure('261', 'Sebnitz', 'PlusBus', 1, platform: '5'),
              _departure('R', 'Zwickau Hauptbahnhof', 'Train', 2, platform: '7'),
              _departure('S1', 'Meißen S-Bf. Triebischtal', 'metropolitan', 4, platform: '9'),
            ],
          },
          '33000037': {
            'name': 'Hauptbahnhof',
            'updated': '19:53',
            'showPlatform': true,
            'departures': [
              _departure('3', 'Cossebaud', 'Tram', 0, delayed: 2, platform: '4'),
              _departure('R', 'Zwickau Hauptbahnhof', 'Train', 0, platform: '14'),
              _departure('8', 'Plauen', 'Tram', 0, platform: '4'),
              _departure('10', 'MESSE DRESDEN', 'Tram', 1, delayed: 3, platform: '2'),
              _departure('7', 'Gorbitz', 'Tram', 2, platform: '2'),
              _departure('S1', 'Meißen S-Bf. Triebischtal', 'metropolitan', 4, platform: '9'),
              _departure('1', 'Friedrichstadt', 'Tram', 5, platform: '6', cancelled: true),
            ],
          },
        },
      },
    });
    addTearDown(() => pluginCardData.set(manifest['id']! as String, const {}));

    final metrics = DashboardMetrics.of(ScreenClass.regular);
    tester.view.physicalSize = const Size(1400, 800);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.reset);
    await tester.pumpWidget(
      MaterialApp(
        theme: buildTheme(Brightness.dark),
        home: Builder(
          builder: (c) => Center(
            child: Row(
              mainAxisSize: MainAxisSize.min,
              children: [
                SizedBox(
                  width: 660,
                  height: 560,
                  child: DashboardCardView(
                    card: DashboardCard.fromJson({'type': card.type}, 'card'),
                    scope: CardScope(manager, DashboardTheme.of(c), metrics),
                  ),
                ),
                const SizedBox(width: 24),
                SizedBox(
                  width: 660,
                  height: 560,
                  child: DashboardCardView(
                    card: DashboardCard.fromJson(
                        {'type': card.type, 'stop_id': '33000012'}, 'card2'),
                    scope: CardScope(manager, DashboardTheme.of(c), metrics),
                  ),
                ),
              ],
            ),
          ),
        ),
      ),
    );
    await tester.pump();
    await tester.pump(const Duration(seconds: 1));
    expect(tester.takeException(), isNull);
    await expectLater(
      find.byType(TemplateCardView).at(0),
      matchesGoldenFile('goldens/dvb-departures.png'),
    );
    await expectLater(
      find.byType(TemplateCardView).at(1),
      matchesGoldenFile('goldens/dvb-departures-postplatz.png'),
    );
  });

  testWidgets('draws the plugin icon', (tester) async {
    // The icon is 256 x 256, drawn like the dashboard's own icons.
    await tester.runAsync(() async {
      await MdiIcons.path('mdi:train');
    });

    await tester.pumpWidget(
      MaterialApp(
        home: Center(
          child: SizedBox(
            width: 256,
            height: 256,
            child: RepaintBoundary(
              key: Key('icon-boundary'),
              child: Container(
                decoration: BoxDecoration(
                  color: Color(0xFF1D2027),
                  borderRadius: BorderRadius.circular(52),
                ),
                child: Center(
                  child: MdiIcon(
                    name: 'mdi:train',
                    size: 160,
                    color: Color(0xFFFDC400),
                    fallback: Icons.train,
                  ),
                ),
              ),
            ),
          ),
        ),
      ),
    );
    await tester.pump();
    await tester.pump(const Duration(seconds: 1));
    await expectLater(
      find.byKey(const Key('icon-boundary')),
      matchesGoldenFile('goldens/icon.png'),
    );
  });
}