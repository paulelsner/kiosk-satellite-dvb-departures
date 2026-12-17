// SPDX-License-Identifier: Apache-2.0
package me.jxl.kiosk.plugins.dvb;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Pure tests for the data mapping, which never touches org.json or the network. */
public final class DvbDeparturesTest {
    private static final long NOW = 1_750_000_000_000L;

    public static void main(String[] args) {
        // parseTime
        assert DvbDeparturesPlugin.parseTime("/Date(1752611700000-0000)/") != null
            && DvbDeparturesPlugin.parseTime("/Date(1752611700000-0000)/") == 1752611700000L;
        assert DvbDeparturesPlugin.parseTime("/Date(1752611700000+0200)/") != null
            && DvbDeparturesPlugin.parseTime("/Date(1752611700000+0200)/") == 1752611700000L;
        assert DvbDeparturesPlugin.parseTime(null) == null;
        assert DvbDeparturesPlugin.parseTime("") == null;
        assert DvbDeparturesPlugin.parseTime("not a date at all") == null;

        // isCancelled
        assert DvbDeparturesPlugin.isCancelled("Cancelled");
        assert DvbDeparturesPlugin.isCancelled("Aborted");
        assert DvbDeparturesPlugin.isCancelled("Annulliert");
        assert !DvbDeparturesPlugin.isCancelled("InTime");
        assert !DvbDeparturesPlugin.isCancelled("Delayed");

        // buildSchedule: keeps cancelled departures marked, sorts live before cancelled, computes minutes and delay.
        Map<String, Object> raw = new LinkedHashMap<>();
        raw.put("Name", "Hauptbahnhof");
        Map<String, Object> sooner = departure("8", "Johannstadt", "3", NOW + 150_000, NOW + 270_000);
        Map<String, Object> later = departure("11", "Bühlau", "7", NOW + 600_000, NOW + 600_000);
        Map<String, Object> cancelled = departure("9", "Meuselwitz", "1", NOW + 300_000, NOW + 300_000);
        cancelled.put("State", "Cancelled");
        Map<String, Object> noTime = departure("10", "Freiberg", "2", null, null);
        List<Map<String, Object>> list = new ArrayList<>();
        list.add(later);
        list.add(sooner);
        list.add(cancelled);
        list.add(noTime);
        raw.put("Departures", list);
        raw.put("ExpirationTime", "/Date(" + (NOW + 45_000) + "-0000)/");

        Map<String, Object> data = DvbDeparturesPlugin.buildSchedule(raw, NOW, 6, 0);
        assert "Hauptbahnhof".equals(data.get("name"));
        assert data.get("expiration") != null : data;
        assert ((Number) data.get("expiration")).longValue() == NOW + 45_000 : data;
        List<?> departures = (List<?>) data.get("departures");
        assert departures.size() == 3 : departures;

        Map<?, ?> first = (Map<?, ?>) departures.get(0);
        assert "8".equals(first.get("line")) : first;
        assert "Johannstadt".equals(first.get("direction")) : first;
        assert "3".equals(first.get("platform")) : first;
        assert ((Number) first.get("minutes")).intValue() == 4 : first;
        assert ((Number) first.get("delayed")).intValue() == 2 : first;
        assert first.get("time") != null : first;
        assert !((Boolean) first.get("cancelled")) : first;

        Map<?, ?> second = (Map<?, ?>) departures.get(1);
        assert "11".equals(second.get("line")) : second;
        assert "7".equals(second.get("platform")) : second;
        assert ((Number) second.get("minutes")).intValue() == 10 : second;
        assert ((Number) second.get("delayed")).intValue() == 0 : second;
        assert !((Boolean) second.get("cancelled")) : second;

        Map<?, ?> third = (Map<?, ?>) departures.get(2);
        assert "9".equals(third.get("line")) : third;
        assert (Boolean) third.get("cancelled") : third;

        // The max departures setting caps the list, keeping the live ones first.
        Map<String, Object> limited = DvbDeparturesPlugin.buildSchedule(raw, NOW, 2, 0);
        List<?> capped = (List<?>) limited.get("departures");
        assert capped.size() == 2 : capped;
        assert "8".equals(((Map<?, ?>) capped.get(0)).get("line")) : capped;
        assert "11".equals(((Map<?, ?>) capped.get(1)).get("line")) : capped;

        // The minimum-minutes filter drops imminent departures (live and cancelled alike).
        Map<String, Object> filtered = DvbDeparturesPlugin.buildSchedule(raw, NOW, 6, 5);
        List<?> filteredDepartures = (List<?>) filtered.get("departures");
        // sooner (4 min) is dropped; later (10 min) and cancelled (5 min) survive.
        assert filteredDepartures.size() == 2 : filteredDepartures;
        assert "11".equals(((Map<?, ?>) filteredDepartures.get(0)).get("line")) : filteredDepartures;
        assert "9".equals(((Map<?, ?>) filteredDepartures.get(1)).get("line")) : filteredDepartures;
        // Raising the bar drops the cancelled 5-minute row too.
        Map<String, Object> filteredStrict = DvbDeparturesPlugin.buildSchedule(raw, NOW, 6, 6);
        List<?> strictDepartures = (List<?>) filteredStrict.get("departures");
        assert strictDepartures.size() == 1 : strictDepartures;
        assert "11".equals(((Map<?, ?>) strictDepartures.get(0)).get("line")) : strictDepartures;

        // No expiration in the response leaves it null.
        Map<String, Object> noExpiration = new LinkedHashMap<>(raw);
        noExpiration.remove("ExpirationTime");
        assert DvbDeparturesPlugin.buildSchedule(noExpiration, NOW, 6, 0).get("expiration") == null;

        // Platform is omitted when it is empty.
        Map<String, Object> noPlatform = departure("66", "Mockritz", "", NOW + 1000, NOW + 1000);
        Map<String, Object> raw2 = new LinkedHashMap<>(raw);
        raw2.put("Departures", new ArrayList<>(java.util.Collections.singletonList(noPlatform)));
        Map<String, Object> noPlatformData = DvbDeparturesPlugin.buildSchedule(raw2, NOW, 6, 0);
        Map<?, ?> only = (Map<?, ?>) ((List<?>) noPlatformData.get("departures")).get(0);
        assert !only.containsKey("platform") : only;

        // Vehicle mode: pill label and color come from the raw Mot key.
        assert "Tram".equals(first.get("pillLabel")) && "#DD0B2F".equals(first.get("pillColor")) : first;
        Map<String, Object> bus = departure("68", "Goppeln", null, NOW + 100_000, NOW + 100_000);
        bus.put("Mot", "CityBus");
        Map<String, Object> busRaw = new LinkedHashMap<>(raw);
        busRaw.put("Departures", new ArrayList<>(java.util.Collections.singletonList(bus)));
        Map<String, Object> busData = DvbDeparturesPlugin.buildSchedule(busRaw, NOW, 6, 0);
        Map<?, ?> busDep = (Map<?, ?>) ((List<?>) busData.get("departures")).get(0);
        assert "BUS".equals(busDep.get("pillLabel")) && "#005E79".equals(busDep.get("pillColor")) : busDep;
        Map<String, Object> other = departure("12", "Striesen", null, NOW + 100_000, NOW + 100_000);
        other.put("Mot", "Ferry");
        Map<String, Object> otherRaw = new LinkedHashMap<>(raw);
        otherRaw.put("Departures", new ArrayList<>(java.util.Collections.singletonList(other)));
        Map<String, Object> otherData = DvbDeparturesPlugin.buildSchedule(otherRaw, NOW, 6, 0);
        Map<?, ?> otherDep = (Map<?, ?>) ((List<?>) otherData.get("departures")).get(0);
        assert "Ferry".equals(otherDep.get("pillLabel")) && "#464a56".equals(otherDep.get("pillColor")) : otherDep;
        Map<String, Object> plusBus = departure("261", "Sebnitz", null, NOW + 100_000, NOW + 100_000);
        plusBus.put("Mot", "PlusBus");
        Map<String, Object> plusBusRaw = new LinkedHashMap<>(raw);
        plusBusRaw.put("Departures", new ArrayList<>(java.util.Collections.singletonList(plusBus)));
        Map<String, Object> plusBusData = DvbDeparturesPlugin.buildSchedule(plusBusRaw, NOW, 6, 0);
        Map<?, ?> plusBusDep = (Map<?, ?>) ((List<?>) plusBusData.get("departures")).get(0);
        assert "+BUS".equals(plusBusDep.get("pillLabel")) && "#A31977".equals(plusBusDep.get("pillColor")) : plusBusDep;
        Map<String, Object> train = departure("8", "Hellerau", null, NOW + 100_000, NOW + 100_000);
        train.put("Mot", "Train");
        Map<String, Object> trainRaw = new LinkedHashMap<>(raw);
        trainRaw.put("Departures", new ArrayList<>(java.util.Collections.singletonList(train)));
        Map<String, Object> trainData = DvbDeparturesPlugin.buildSchedule(trainRaw, NOW, 6, 0);
        Map<?, ?> trainDep = (Map<?, ?>) ((List<?>) trainData.get("departures")).get(0);
        assert "Train".equals(trainDep.get("pillLabel")) && "#00A15E".equals(trainDep.get("pillColor")) : trainDep;

        // Vehicle shapes: the official sign draws the tram as a rectangle and every other class as a circle.
        assert !((Boolean) first.get("pillCircle")) : first;
        assert (Boolean) busDep.get("pillCircle") : busDep;
        assert (Boolean) otherDep.get("pillCircle") : otherDep;
        assert (Boolean) trainDep.get("pillCircle") : trainDep;
        Map<String, Object> metropolitan = departure("S1", "Meißen S-Bf. Triebischtal", null, NOW + 100_000, NOW + 100_000);
        metropolitan.put("Mot", "metropolitan");
        Map<String, Object> metropolitanRaw = new LinkedHashMap<>(raw);
        metropolitanRaw.put("Departures", new ArrayList<>(java.util.Collections.singletonList(metropolitan)));
        Map<String, Object> metropolitanData = DvbDeparturesPlugin.buildSchedule(metropolitanRaw, NOW, 6, 0);
        Map<?, ?> metropolitanDep = (Map<?, ?>) ((List<?>) metropolitanData.get("departures")).get(0);
        assert "S".equals(metropolitanDep.get("pillLabel")) : metropolitanDep;
        assert "#009551".equals(metropolitanDep.get("pillColor")) : metropolitanDep;
        assert (Boolean) metropolitanDep.get("pillCircle") : metropolitanDep;

        // The stops every card asks for, read from the getCardSettings reply.
        Map<String, Object> settings = new LinkedHashMap<>();
        Map<String, Object> cards = new LinkedHashMap<>();
        List<Object> cardListA = new ArrayList<>();
        Map<String, Object> cardA = new LinkedHashMap<>();
        cardA.put("stop_id", "33000037");
        Map<String, Object> cardB = new LinkedHashMap<>();
        cardB.put("stop_id", "33000012");
        cardListA.add(cardA);
        cardListA.add(cardB);
        cards.put("next-departures", cardListA);
        List<Object> cardListB = new ArrayList<>();
        Map<String, Object> cardC = new LinkedHashMap<>();
        cardC.put("stop_id", "33000037"); // the same stop again
        cardListB.add(cardC);
        cards.put("other-card", cardListB);
        settings.put("cards", cards);
        List<String> stops = DvbDeparturesPlugin.stopIdsFromCardSettings(settings, "99999999");
        assert stops.size() == 2 && "33000037".equals(stops.get(0)) && "33000012".equals(stops.get(1)) : stops;
        // No card names a stop: the plugin's default one stands in.
        List<String> fallback = DvbDeparturesPlugin.stopIdsFromCardSettings(new LinkedHashMap<>(), "33000037");
        assert fallback.size() == 1 && "33000037".equals(fallback.get(0)) : fallback;
        // Blank stop ids are skipped.
        Map<String, Object> blankSettings = new LinkedHashMap<>();
        Map<String, Object> blankCards = new LinkedHashMap<>();
        List<Object> blankList = new ArrayList<>();
        Map<String, Object> blankCard = new LinkedHashMap<>();
        blankCard.put("stop_id", "  ");
        blankList.add(blankCard);
        blankCards.put("next-departures", blankList);
        blankSettings.put("cards", blankCards);
        List<String> blankStops = DvbDeparturesPlugin.stopIdsFromCardSettings(blankSettings, "33000037");
        assert blankStops.size() == 1 && "33000037".equals(blankStops.get(0)) : blankStops;

        System.out.println("DvbDeparturesTest: ok");
    }

    private static Map<String, Object> departure(String line, String direction, String platform, Long scheduled, Long real) {
        Map<String, Object> raw = new LinkedHashMap<>();
        raw.put("LineName", line);
        raw.put("Direction", direction);
        raw.put("State", "InTime");
        raw.put("Mot", "Tram");
        if (scheduled != null) raw.put("ScheduledTime", "/Date(" + scheduled + "-0000)/");
        if (real != null) raw.put("RealTime", "/Date(" + real + "-0000)/");
        if (platform != null) {
            Map<String, Object> platformMap = new HashMap<>();
            platformMap.put("Name", platform);
            raw.put("Platform", platformMap);
        }
        return raw;
    }
}
