package com.example.glyphtemp;

import android.Manifest;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.location.Address;
import android.location.Geocoder;
import android.location.Location;
import android.location.LocationManager;
import android.util.Log;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/** Location -> meteo.lt place -> forecast. Blocking: call from a background thread. */
public final class WeatherRepository {

    private static final String TAG = "GlyphTemp";
    private static final String PREFS = "glyph_temp";
    private static final float RERESOLVE_METERS = 5_000f;

    private final Context ctx;
    private final SharedPreferences prefs;

    public WeatherRepository(Context ctx) {
        this.ctx = ctx.getApplicationContext();
        this.prefs = this.ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public MeteoClient.Forecast load() throws Exception {
        String code = currentPlaceCode();
        MeteoClient.Forecast f = MeteoClient.fetchForecast(code);
        prefs.edit().putString("place_name", f.placeName).apply();
        return f;
    }

    public String lastPlaceName() {
        return prefs.getString("place_name", null);
    }

    /** Resolves (and caches) the place code; only re-resolves after moving more than 5 km. */
    String currentPlaceCode() throws Exception {
        String cached = prefs.getString("place_code", null);
        Location loc = getLocation();
        if (loc == null) {
            Log.w(TAG, "No location available, using cached place " + cached);
            return cached != null ? cached : "vilnius";
        }
        if (cached != null && prefs.contains("place_lat")) {
            float[] d = new float[1];
            Location.distanceBetween(loc.getLatitude(), loc.getLongitude(),
                    prefs.getFloat("place_lat", 0), prefs.getFloat("place_lon", 0), d);
            if (d[0] < RERESOLVE_METERS) return cached;
        }

        List<String> hints = new ArrayList<>();
        try {
            Geocoder geocoder = new Geocoder(ctx, new Locale("lt", "LT"));
            @SuppressWarnings("deprecation")
            List<Address> res = geocoder.getFromLocation(loc.getLatitude(), loc.getLongitude(), 1);
            if (res != null && !res.isEmpty()) {
                Address a = res.get(0);
                hints.add(a.getLocality());
                hints.add(a.getSubLocality());
                hints.add(a.getSubAdminArea() == null ? null
                        : a.getSubAdminArea().replaceAll("(?i)\\s*(rajono|miesto)?\\s*savivaldybė", ""));
            }
        } catch (Exception e) {
            Log.w(TAG, "Geocoder failed", e);
        }

        String code = MeteoClient.resolvePlaceCode(loc.getLatitude(), loc.getLongitude(), hints);
        Log.i(TAG, "Resolved " + hints + " -> " + code);
        prefs.edit()
                .putString("place_code", code)
                .putFloat("place_lat", (float) loc.getLatitude())
                .putFloat("place_lon", (float) loc.getLongitude())
                .apply();
        return code;
    }

    private Location getLocation() {
        if (ctx.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)
                != PackageManager.PERMISSION_GRANTED) return null;
        LocationManager lm = ctx.getSystemService(LocationManager.class);
        try {
            String[] providers = {LocationManager.FUSED_PROVIDER, LocationManager.NETWORK_PROVIDER,
                    LocationManager.GPS_PROVIDER};
            Location best = null;
            for (String p : providers) {
                if (!lm.getAllProviders().contains(p)) continue;
                Location l = lm.getLastKnownLocation(p);
                if (l != null && (best == null || l.getTime() > best.getTime())) best = l;
            }
            // Fresh enough (< 30 min)? use it.
            if (best != null && System.currentTimeMillis() - best.getTime() < 30 * 60_000L) return best;

            String provider = lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
                    ? LocationManager.NETWORK_PROVIDER : LocationManager.FUSED_PROVIDER;
            CountDownLatch latch = new CountDownLatch(1);
            AtomicReference<Location> out = new AtomicReference<>();
            lm.getCurrentLocation(provider, null, Executors.newSingleThreadExecutor(), l -> {
                out.set(l);
                latch.countDown();
            });
            latch.await(15, TimeUnit.SECONDS);
            return out.get() != null ? out.get() : best;
        } catch (SecurityException | InterruptedException | IllegalArgumentException e) {
            Log.w(TAG, "Location failed", e);
            return null;
        }
    }
}
