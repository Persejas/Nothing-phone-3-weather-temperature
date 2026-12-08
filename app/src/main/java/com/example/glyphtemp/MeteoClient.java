package com.example.glyphtemp;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.Normalizer;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Minimal client for https://api.meteo.lt/v1/ (Lithuanian Hydrometeorological Service).
 *
 *   GET /places                              -> [{code, name, administrativeDivision, countryCode}]
 *   GET /places/{code}                       -> {..., coordinates:{latitude, longitude}}
 *   GET /places/{code}/forecasts/long-term   -> {place, forecastTimestamps:[{forecastTimeUtc, airTemperature, feelsLikeTemperature, ...}]}
 *
 * meteo.lt has no "search by coordinates" endpoint, so the nearest place is resolved from the
 * device's reverse-geocoded town name, falling back to the nearest major Lithuanian city.
 * Keep requests low: the API allows ~180 requests/minute per IP.
 */
public final class MeteoClient {

    private static final String BASE = "https://api.meteo.lt/v1/";

    /** Fallback when the town name cannot be matched: code, lat, lon. */
    private static final Object[][] MAJOR_CITIES = {
            {"vilnius", 54.6872, 25.2797}, {"kaunas", 54.8985, 23.9036}, {"klaipeda", 55.7033, 21.1443},
            {"siauliai", 55.9349, 23.3137}, {"panevezys", 55.7348, 24.3575}, {"alytus", 54.3963, 24.0458},
            {"marijampole", 54.5593, 23.3541}, {"mazeikiai", 56.3092, 22.3415}, {"jonava", 55.0722, 24.2795},
            {"utena", 55.4979, 25.5994}, {"kedainiai", 55.2883, 23.9748}, {"telsiai", 55.9814, 22.2472},
            {"taurage", 55.2522, 22.2897}, {"ukmerge", 55.2500, 24.7500}, {"visaginas", 55.5947, 26.4389},
            {"palanga", 55.9175, 21.0686}, {"druskininkai", 54.0167, 23.9667}, {"birzai", 56.2000, 24.7500},
            {"rokiskis", 55.9667, 25.5833}, {"elektrenai", 54.7853, 24.6614},
    };

    public static final class Forecast {
        public final String placeName;
        public final double temperature;
        public final double feelsLike;
        public final double[] trend;       // hourly air temperature, starting now
        public final double[] trendFeels;

        Forecast(String placeName, double temperature, double feelsLike, double[] trend, double[] trendFeels) {
            this.placeName = placeName;
            this.temperature = temperature;
            this.feelsLike = feelsLike;
            this.trend = trend;
            this.trendFeels = trendFeels;
        }
    }

    private MeteoClient() {}

    /**
     * Picks the meteo.lt place code nearest to the given point.
     * @param townHints reverse-geocoded names, most specific first (locality, sub-admin area...)
     */
    public static String resolvePlaceCode(double lat, double lon, List<String> townHints) throws Exception {
        JSONArray places = new JSONArray(get(BASE + "places"));

        for (String hint : townHints) {
            if (hint == null || hint.isEmpty()) continue;
            String want = normalize(hint);
            List<String> matches = new ArrayList<>();
            for (int i = 0; i < places.length(); i++) {
                JSONObject p = places.getJSONObject(i);
                if (!"LT".equalsIgnoreCase(p.optString("countryCode", "LT"))) continue;
                if (normalize(p.getString("name")).equals(want)) matches.add(p.getString("code"));
            }
            if (matches.size() == 1) return matches.get(0);
            if (matches.size() > 1) {
                // Same village name in several districts: choose the closest one (cap lookups).
                String best = null;
                double bestD = Double.MAX_VALUE;
                for (String code : matches.subList(0, Math.min(matches.size(), 8))) {
                    JSONObject c = new JSONObject(get(BASE + "places/" + code)).getJSONObject("coordinates");
                    double d = dist(lat, lon, c.getDouble("latitude"), c.getDouble("longitude"));
                    if (d < bestD) { bestD = d; best = code; }
                }
                if (best != null) return best;
            }
        }
        return nearestMajorCity(lat, lon);
    }

    public static String nearestMajorCity(double lat, double lon) {
        String best = "vilnius";
        double bestD = Double.MAX_VALUE;
        for (Object[] c : MAJOR_CITIES) {
            double d = dist(lat, lon, (Double) c[1], (Double) c[2]);
            if (d < bestD) { bestD = d; best = (String) c[0]; }
        }
        return best;
    }

    public static Forecast fetchForecast(String placeCode) throws Exception {
        JSONObject root = new JSONObject(get(BASE + "places/" + placeCode + "/forecasts/long-term"));
        String name = root.getJSONObject("place").optString("name", placeCode);
        JSONArray ts = root.getJSONArray("forecastTimestamps");

        SimpleDateFormat fmt = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US);
        fmt.setTimeZone(TimeZone.getTimeZone("UTC"));
        long now = System.currentTimeMillis();

        // Entry closest to "now"
        int start = 0;
        long bestDiff = Long.MAX_VALUE;
        for (int i = 0; i < ts.length(); i++) {
            long t = fmt.parse(ts.getJSONObject(i).getString("forecastTimeUtc")).getTime();
            long diff = Math.abs(t - now);
            if (diff < bestDiff) { bestDiff = diff; start = i; }
        }

        int n = Math.min(13, ts.length() - start);
        double[] trend = new double[n];
        double[] feels = new double[n];
        for (int i = 0; i < n; i++) {
            JSONObject o = ts.getJSONObject(start + i);
            trend[i] = o.getDouble("airTemperature");
            feels[i] = o.optDouble("feelsLikeTemperature", trend[i]);
        }
        return new Forecast(name, trend[0], feels[0], trend, feels);
    }

    // ---- helpers ----

    /** "Šiauliai" -> "siauliai", "Naujoji Akmenė" -> "naujoji-akmene" (matches meteo.lt codes/names). */
    static String normalize(String s) {
        String n = Normalizer.normalize(s.trim().toLowerCase(Locale.ROOT), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "");
        return n.replaceAll("[^a-z0-9]+", "-").replaceAll("(^-|-$)", "");
    }

    private static double dist(double lat1, double lon1, double lat2, double lon2) {
        double x = Math.toRadians(lon2 - lon1) * Math.cos(Math.toRadians((lat1 + lat2) / 2));
        double y = Math.toRadians(lat2 - lat1);
        return Math.sqrt(x * x + y * y) * 6371.0;
    }

    private static String get(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(10_000);
        c.setReadTimeout(15_000);
        c.setRequestProperty("Accept", "application/json");
        try {
            int code = c.getResponseCode();
            if (code != 200) throw new Exception("HTTP " + code + " for " + url);
            try (InputStream in = c.getInputStream()) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                int r;
                while ((r = in.read(buf)) != -1) out.write(buf, 0, r);
                return out.toString("UTF-8");
            }
        } finally {
            c.disconnect();
        }
    }
}
