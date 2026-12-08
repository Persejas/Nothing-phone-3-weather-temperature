package com.example.glyphtemp;

import android.Manifest;
import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.Locale;

/** Setup screen: grant location, test the fetch, and jump to the Glyph Toys manager. */
public class MainActivity extends Activity {

    private static final int REQ_FOREGROUND = 1;
    private static final int REQ_BACKGROUND = 2;

    private TextView status;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        int pad = (int) (24 * getResources().getDisplayMetrics().density);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setPadding(pad, pad * 2, pad, pad);

        TextView title = new TextView(this);
        title.setText("Glyph Temperature");
        title.setTextSize(24);
        root.addView(title);

        TextView help = new TextView(this);
        help.setText("Shows the current temperature for your location on the Glyph Matrix, "
                + "using meteo.lt (Lithuania only).\n\n"
                + "1. Allow location, then choose \"Allow all the time\" so the toy can update in the background.\n"
                + "2. Add \"Temperature\" in the Glyph Toys manager.\n"
                + "3. Press the Glyph Button to cycle to it. Long press = refresh, hold = feels like.\n");
        help.setPadding(0, pad, 0, pad);
        root.addView(help);

        Button perm = new Button(this);
        perm.setText("Allow location");
        perm.setOnClickListener(v -> requestLocation());
        root.addView(perm);

        Button test = new Button(this);
        test.setText("Test: fetch temperature now");
        test.setOnClickListener(v -> testFetch());
        root.addView(test);

        Button toys = new Button(this);
        toys.setText("Open Glyph Toys manager");
        toys.setOnClickListener(v -> {
            Intent i = new Intent();
            i.setComponent(new ComponentName("com.nothing.thirdparty",
                    "com.nothing.thirdparty.matrix.toys.manager.ToysManagerActivity"));
            try { startActivity(i); } catch (Exception e) { status.setText("Toys manager not found (needs Nothing OS 20250829+)"); }
        });
        root.addView(toys);

        status = new TextView(this);
        status.setPadding(0, pad, 0, 0);
        root.addView(status);

        setContentView(root);
    }

    private void requestLocation() {
        if (checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.ACCESS_COARSE_LOCATION}, REQ_FOREGROUND);
        } else if (checkSelfPermission(Manifest.permission.ACCESS_BACKGROUND_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            // Android opens Settings here; pick "Allow all the time".
            requestPermissions(new String[]{Manifest.permission.ACCESS_BACKGROUND_LOCATION}, REQ_BACKGROUND);
        } else {
            status.setText("Location: allowed all the time ✓");
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        if (requestCode == REQ_FOREGROUND && results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) {
            requestLocation(); // continue to background permission
        } else if (requestCode == REQ_BACKGROUND) {
            status.setText(results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED
                    ? "Location: allowed all the time ✓"
                    : "Background location denied – the toy will use the last place found while this app was open.");
        }
    }

    private void testFetch() {
        status.setText("Fetching…");
        WeatherRepository repo = new WeatherRepository(this);
        new Thread(() -> {
            String msg;
            try {
                MeteoClient.Forecast f = repo.load();
                msg = String.format(Locale.US, "%s: %.1f°C (feels like %.1f°C)",
                        f.placeName, f.temperature, f.feelsLike);
            } catch (Exception e) {
                msg = "Error: " + e.getMessage();
            }
            String m = msg;
            runOnUiThread(() -> status.setText(m));
        }).start();
    }
}
