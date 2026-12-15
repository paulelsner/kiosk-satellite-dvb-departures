// SPDX-License-Identifier: Apache-2.0
package me.jxl.kiosk.plugins.dvb;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Date;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import me.jxl.kiosk.plugins.KioskPlugin;
import me.jxl.kiosk.plugins.PluginHost;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Publishes the next departures of a DVB / VVO station as card data, which the Next Departures card renders
 * natively. The data is a plain snapshot — maps, lists and strings, ten changes per second at most — so the card
 * draws without animation and costs nothing between refreshes.
 *
 * <p>The refresh is driven by the API's own expiration time when it offers one, falling back to the configured
 * interval otherwise. The card redraws at that moment instead of on a ticker.
 */
public final class DvbDeparturesPlugin implements KioskPlugin {
    static final String API = "https://webapi.vvo-online.de/dm";
    static final String USER_AGENT = "KioskSatelliteDVBDepartures/1.0";
    static final String DEFAULT_STOP_ID = "33000037";
    static final int DEFAULT_REFRESH_SECONDS = 60;
    static final int DEFAULT_MAX_DEPARTURES = 6;
    static final int DEFAULT_MIN_MINUTES = 0;
    static final int MAX_MIN_MINUTES = 60;
    static final int MIN_REFRESH_DELAY_SECONDS = 5;
    static final int MAX_REFRESH_DELAY_SECONDS = 300;
    static final int FETCH_TIMEOUT_MS = 15000;

    private PluginHost host;
    private ScheduledExecutorService timer;
    private ScheduledFuture<?> nextTick;
    private String stopId = DEFAULT_STOP_ID;
    private int refreshSeconds = DEFAULT_REFRESH_SECONDS;
    private int maxDepartures = DEFAULT_MAX_DEPARTURES;
    private int minMinutes = DEFAULT_MIN_MINUTES;

    @Override
    public synchronized void start(PluginHost host, Map<String, Object> settings) {
        this.host = host;
        configure(settings);
        host.log("DVB Departures started");
    }

    @Override
    public synchronized void configure(Map<String, Object> settings) {
        stopId = stringSetting(settings, "stopId", DEFAULT_STOP_ID);
        Object interval = settings.get("refreshInterval");
        refreshSeconds = interval instanceof Number ? Math.max(15, ((Number) interval).intValue()) : DEFAULT_REFRESH_SECONDS;
        Object limit = settings.get("maxDepartures");
        maxDepartures = limit instanceof Number ? Math.max(1, Math.min(20, ((Number) limit).intValue())) : DEFAULT_MAX_DEPARTURES;
        Object minutes = settings.get("minMinutes");
        minMinutes = minutes instanceof Number ? Math.max(0, Math.min(MAX_MIN_MINUTES, ((Number) minutes).intValue())) : DEFAULT_MIN_MINUTES;
        scheduleNext(0);
        host.status("Fetching the next departures…", false);
    }

    @Override
    public void execute(String command, Map<String, Object> arguments) throws Exception {
        // The card shows whatever the plugin last published; a gesture can call this to refresh now.
        if ("refresh".equals(command)) tick();
    }

    @Override
    public void onEvent(String event, Map<String, Object> payload) throws Exception {}

    @Override
    public synchronized void stop() throws Exception {
        if (timer != null) timer.shutdownNow();
        timer = null;
        nextTick = null;
        host = null;
    }

    private void scheduleNext(long delaySeconds) {
        if (timer == null) {
            timer = Executors.newSingleThreadScheduledExecutor(task -> {
                Thread thread = new Thread(task, "dvb-departures-refresh");
                thread.setDaemon(true);
                return thread;
            });
        }
        if (nextTick != null) nextTick.cancel(false);
        nextTick = timer.schedule(this::tick, delaySeconds, TimeUnit.SECONDS);
    }

    private void tick() {
        if (host == null) return;
        try {
            Map<String, Object> data = fetchSchedule();
            Object expiration = data.remove("expiration");
            host.publishCardData("schedule", data);
            host.status("Next departures loaded", false);
            scheduleNext(delaySeconds(expiration));
        } catch (Throwable error) {
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("name", "DVB Departures");
            data.put("updated", "");
            data.put("error", "Could not reach the departure API: " + messageOf(error));
            data.put("departures", new ArrayList<>());
            host.publishCardData("schedule", data);
            host.status("DVB departures failed: " + messageOf(error), true);
            scheduleNext(refreshSeconds);
        }
    }

    private long delaySeconds(Object expiration) {
        if (!(expiration instanceof Number)) return refreshSeconds;
        long ms = ((Number) expiration).longValue() - System.currentTimeMillis();
        if (ms <= 0) return MIN_REFRESH_DELAY_SECONDS;
        return Math.max(MIN_REFRESH_DELAY_SECONDS, Math.min(MAX_REFRESH_DELAY_SECONDS, ms / 1000));
    }

    private Map<String, Object> fetchSchedule() throws IOException, JSONException {
        String url = API + "?format=json&stopId=" + URLEncoder.encode(stopId, StandardCharsets.UTF_8.name()) + "&limit=50";
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        connection.setRequestProperty("User-Agent", USER_AGENT);
        connection.setRequestProperty("Accept", "application/json");
        connection.setConnectTimeout(FETCH_TIMEOUT_MS);
        connection.setReadTimeout(FETCH_TIMEOUT_MS);
        connection.setRequestMethod("GET");
        try {
            int status = connection.getResponseCode();
            if (status < 200 || status >= 300) throw new IOException("HTTP " + status);
            String body = readBody(connection.getInputStream());
            return buildSchedule(toPlain(new JSONObject(body)), System.currentTimeMillis(), maxDepartures, minMinutes);
        } finally {
            connection.disconnect();
        }
    }

    /**
     * Turns the station JSON into the card's data. Pure: it takes plain maps and returns plain maps, which is what
     * the card renders. Only the HTTP layer above knows about org.json. The returned map contains one extra key,
     * {@code expiration}: the API's suggested re-fetch time in epoch milliseconds, or null. It is not what the
     * card renders and is removed before publishing.
     */
    static Map<String, Object> buildSchedule(Map<String, Object> root, long nowMillis, int maxDepartures, int minMinutes) {
        String name = string(root.get("Name"), "DVB Departures");
        String updated = new SimpleDateFormat("HH:mm", Locale.US).format(new Date(nowMillis));
        List<Map<String, Object>> departures = new ArrayList<>();
        Object list = root.get("Departures");
        if (list instanceof List) {
            for (Object item : (List<?>) list) {
                if (!(item instanceof Map)) continue;
                Map<String, Object> raw = (Map<String, Object>) item;
                String state = string(raw.get("State"), "");
                boolean cancelled = isCancelled(state);
                Long scheduled = parseTime(raw.get("ScheduledTime"));
                Long real = parseTime(raw.get("RealTime"));
                if (scheduled == null && real == null) continue;
                Map<String, Object> departure = new LinkedHashMap<>();
                String mode = string(raw.get("Mot"), "");
                departure.put("line", string(raw.get("LineName"), ""));
                departure.put("direction", string(raw.get("Direction"), ""));
                departure.put("mode", mode);
                departure.put("pillLabel", pillLabel(mode));
                departure.put("pillColor", pillColor(mode));
                Object platform = raw.get("Platform");
                if (platform instanceof Map) {
                    String platformName = string(((Map<String, Object>) platform).get("Name"), "");
                    if (platformName.length() > 0) departure.put("platform", platformName);
                }
                long time = real != null ? real : scheduled;
                departure.put("time", time / 1000L);
                long minutes = Math.max(0, (time - nowMillis) / 60000L);
                departure.put("minutes", minutes);
                long delayed = scheduled != null && real != null ? Math.max(0, real - scheduled) : 0;
                departure.put("delayed", (int) Math.round(delayed / 60000.0));
                departure.put("cancelled", cancelled);
                departure.put("state", state);
                // Departures leaving in fewer than minMinutes minutes are filtered out: they are not useful
                // if the rider needs that much time to reach the station. Cancelled rows follow the same rule.
                if (minutes < minMinutes) continue;
                departures.add(departure);
            }
        }
        // Live departures first, then cancelled ones, each in time order.
        departures.sort((a, b) -> {
            int live = ((Boolean) b.get("cancelled") ? 0 : 1) - ((Boolean) a.get("cancelled") ? 0 : 1);
            if (live != 0) return live;
            return Long.compare(((Number) a.get("time")).longValue(), ((Number) b.get("time")).longValue()); // time order
        });
        if (departures.size() > maxDepartures) {
            departures = new ArrayList<>(departures.subList(0, Math.max(0, maxDepartures)));
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("name", name);
        data.put("updated", updated);
        data.put("departures", departures);
        Long expiration = parseTime(root.get("ExpirationTime"));
        data.put("expiration", expiration);
        return data;
    }

    /** What the small pill above the line shows: the vehicle class in the card's own words, not the raw Mot key. */
    static String pillLabel(String mode) {
        if (mode == null) return "";
        String m = mode.trim();
        if (m.length() == 0) return "";
        if ("Tram".equals(m)) return "Tram";
        if ("CityBus".equals(m) || "Bus".equals(m)) return "BUS";
        return m;
    }

    /** The official DVB badge colors: tram red, bus teal, everything else neutral slate. */
    static String pillColor(String mode) {
        if (mode == null) return "#464a56";
        String m = mode.trim();
        if ("Tram".equals(m)) return "#DD0B2F";
        if ("CityBus".equals(m) || "Bus".equals(m)) return "#005E79";
        return "#464a56";
    }

    static boolean isCancelled(String state) {
        String s = state == null ? "" : state.toLowerCase(Locale.US);
        return s.contains("cancel") || s.contains("annulli") || s.contains("abort");
    }

    static Long parseTime(Object value) {
        if (value == null) return null;
        String s = String.valueOf(value).trim();
        if (s.length() == 0 || "null".equalsIgnoreCase(s)) return null;
        // The VVO format: /Date(1752611700000-0000)/ — the first ten-digit number is the epoch in ms.
        java.util.regex.Matcher matcher = java.util.regex.Pattern.compile("(\\d{10,13})").matcher(s);
        if (matcher.find()) {
            try {
                return Long.parseLong(matcher.group(1));
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        // Fallback: ISO-8601 text such as "2026-12-11T15:30:00Z" or with a colon offset.
        for (String pattern : new String[] {"yyyy-MM-dd'T'HH:mm:ssXXX", "yyyy-MM-dd'T'HH:mm:ss"}) {
            try {
                SimpleDateFormat formatter = new SimpleDateFormat(pattern, Locale.US);
                formatter.setTimeZone(java.util.TimeZone.getTimeZone("UTC"));
                return formatter.parse(s).getTime();
            } catch (Exception ignored) {
                // Try the next pattern.
            }
        }
        return null;
    }

    private static String string(Object value, String fallback) {
        if (value == null) return fallback;
        String s = String.valueOf(value).trim();
        return s.length() == 0 ? fallback : s;
    }

    private static String stringSetting(Map<String, Object> settings, String key, String fallback) {
        Object value = settings.get(key);
        if (value instanceof String) {
            String s = ((String) value).trim();
            if (s.length() > 0) return s;
        }
        return fallback;
    }

    private static String messageOf(Throwable error) {
        String message = error.getMessage();
        return message == null ? error.getClass().getSimpleName() : message;
    }

    private static String readBody(InputStream in) throws IOException {
        StringBuilder content = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) content.append(line);
        }
        return content.toString();
    }

    /** Turns org.json into plain values so the mapping above never sees JSON types. */
    private static Map<String, Object> toPlain(JSONObject object) throws JSONException {
        Map<String, Object> map = new LinkedHashMap<>();
        java.util.Iterator<String> iterator = object.keys();
        while (iterator.hasNext()) {
            String key = iterator.next();
            map.put(key, toPlainValue(object.get(key)));
        }
        return map;
    }

    private static Object toPlainValue(Object value) throws JSONException {
        if (value instanceof JSONObject) return toPlain((JSONObject) value);
        if (value instanceof JSONArray) {
            List<Object> list = new ArrayList<>();
            for (int i = 0; i < ((JSONArray) value).length(); i++) list.add(toPlainValue(((JSONArray) value).get(i)));
            return list;
        }
        return value;
    }
}
