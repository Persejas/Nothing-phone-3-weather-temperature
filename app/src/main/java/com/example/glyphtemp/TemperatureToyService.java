package com.example.glyphtemp;

import android.app.Service;
import android.content.ComponentName;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Message;
import android.os.Messenger;
import android.util.Log;

import com.nothing.ketchum.Glyph;
import com.nothing.ketchum.GlyphException;
import com.nothing.ketchum.GlyphMatrixManager;
import com.nothing.ketchum.GlyphToy;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Glyph Toy for Nothing Phone (3): shows the current temperature at your location
 * on the 25x25 Glyph Matrix, with a 12-hour trend line underneath.
 *
 *  - Selected (short press cycle): fetches and shows the temperature
 *  - Long press:                   force refresh
 *  - Hold / release:               show "feels like" while held
 *  - AOD:                          updates once a minute, refetches every 15 min
 */
public class TemperatureToyService extends Service {

    private static final String TAG = "GlyphTemp";
    private static final long REFRESH_MS = 15 * 60_000L;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService io = Executors.newSingleThreadExecutor();

    private GlyphMatrixManager gm;
    private WeatherRepository repo;
    private MeteoClient.Forecast forecast;
    private long lastFetch;
    private boolean fetching;
    private boolean showFeelsLike;
    private int loadingPhase;

    private final Runnable periodicRefresh = new Runnable() {
        @Override public void run() {
            refresh();
            main.postDelayed(this, REFRESH_MS);
        }
    };

    private final Runnable loadingAnim = new Runnable() {
        @Override public void run() {
            if (forecast == null && fetching) {
                push(MatrixRenderer.renderLoading(loadingPhase++));
                main.postDelayed(this, 300);
            }
        }
    };

    private final Messenger messenger = new Messenger(new Handler(Looper.getMainLooper()) {
        @Override public void handleMessage(Message msg) {
            if (msg.what != GlyphToy.MSG_GLYPH_TOY) { super.handleMessage(msg); return; }
            Bundle b = msg.getData();
            String event = b.getString(GlyphToy.MSG_GLYPH_TOY_DATA);
            if (event == null) return;
            switch (event) {
                case GlyphToy.EVENT_CHANGE:       // long press
                    refresh();
                    break;
                case GlyphToy.EVENT_ACTION_DOWN:
                    showFeelsLike = true;
                    draw();
                    break;
                case GlyphToy.EVENT_ACTION_UP:
                    showFeelsLike = false;
                    draw();
                    break;
                case GlyphToy.EVENT_AOD:          // every minute in always-on mode
                    if (System.currentTimeMillis() - lastFetch > REFRESH_MS) refresh(); else draw();
                    break;
            }
        }
    });

    @Override
    public IBinder onBind(Intent intent) {
        repo = new WeatherRepository(this);
        gm = GlyphMatrixManager.getInstance(getApplicationContext());
        gm.init(new GlyphMatrixManager.Callback() {
            @Override public void onServiceConnected(ComponentName name) {
                gm.register(Glyph.DEVICE_23112);   // Nothing Phone (3)
                main.post(periodicRefresh);
            }
            @Override public void onServiceDisconnected(ComponentName name) {}
        });
        return messenger.getBinder();
    }

    @Override
    public boolean onUnbind(Intent intent) {
        main.removeCallbacksAndMessages(null);
        if (gm != null) {
            gm.turnOff();
            gm.unInit();
            gm = null;
        }
        return false;
    }

    @Override
    public void onDestroy() {
        io.shutdownNow();
        super.onDestroy();
    }

    private void refresh() {
        if (fetching) return;
        fetching = true;
        if (forecast == null) main.post(loadingAnim);
        io.execute(() -> {
            MeteoClient.Forecast f = null;
            try {
                f = repo.load();
            } catch (Exception e) {
                Log.e(TAG, "Weather fetch failed", e);
            }
            MeteoClient.Forecast result = f;
            main.post(() -> {
                fetching = false;
                if (result != null) {
                    forecast = result;
                    lastFetch = System.currentTimeMillis();
                }
                draw();
            });
        });
    }

    private void draw() {
        if (forecast == null) {
            if (!fetching) push(MatrixRenderer.render(null, null, false)); // "--°"
            return;
        }
        if (showFeelsLike) {
            push(MatrixRenderer.render(forecast.feelsLike, forecast.trendFeels, true));
        } else {
            push(MatrixRenderer.render(forecast.temperature, forecast.trend, false));
        }
    }

    private void push(int[] frame) {
        if (gm == null) return;
        try {
            gm.setMatrixFrame(frame);
        } catch (GlyphException e) {
            Log.e(TAG, "setMatrixFrame failed", e);
        }
    }
}
