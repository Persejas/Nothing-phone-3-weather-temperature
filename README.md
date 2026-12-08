# Glyph Temperature – Nothing Phone (3) Glyph Toy

A Glyph Toy that shows the current air temperature at your location on the
25×25 Glyph Matrix of the **Nothing Phone (3)**, using the Lithuanian
Hydrometeorological Service API (https://api.meteo.lt/v1/).

```
        -12°        big number = current temperature
     ‾‾\__/‾‾       dim line underneath = next 12 hours (bright dot = now)
```

> **Coverage:** meteo.lt only has forecasts for Lithuania. Outside Lithuania the
> toy shows the nearest Lithuanian city.

## Requirements
- Nothing Phone (3) (Glyph Matrix), Android 13+ (Nothing OS)
- Internet and location access

## Option A – Install the ready-made APK (no tools needed)
1. On the phone, open the repository's **[Releases](../../releases)** page and download
   `glyph-temperature.apk` from the latest release.
   (No release yet? Open the **[Actions](../../actions)** tab, pick the latest green
   *Build APK* run and download the `glyph-temperature-apk` artifact – you need to be
   signed in to GitHub, and the file comes zipped.)
2. Open the APK and allow *Install unknown apps* for your browser/file manager when asked.
3. Continue with **First-time setup** below.

> Release APKs are debug-signed by GitHub Actions. If an update refuses to install
> ("package conflicts"), uninstall the old version first.

## Option B – Build it yourself
1. Install [Android Studio](https://developer.android.com/studio).
2. Get the code:
   ```bash
   git clone https://github.com/Persejas/nothing-phone-3-weather-temperature.git
   ```
   or use **Code → Download ZIP** on GitHub and unzip it.
3. In Android Studio: **File → Open** and select the `nothing-phone-3-weather-temperature`
   folder. Wait for the Gradle sync to finish (the first one downloads the Android SDK
   pieces and Nothing's Glyph Matrix SDK – see note below).
4. On the phone enable **Developer options → USB debugging**, connect it by USB and
   accept the prompt.
5. Choose the **app** configuration and your phone at the top, then press **Run ▶**.

Command line alternative (needs the Android SDK installed and `ANDROID_HOME` set):
```bash
./gradlew installDebug        # Windows: gradlew.bat installDebug
```

## First-time setup (on the phone)
1. Open the **Glyph Temperature** app.
2. Tap **Allow location**, then choose **Allow all the time** (so the toy can update
   while the app is closed).
3. Tap **Test: fetch temperature now** – you should see your place and temperature.
4. Tap **Open Glyph Toys manager** and add **Temperature**.
5. Short-press the Glyph Button on the back until the toy appears.

## Controls
| Action | Result |
|---|---|
| Short press (cycle to toy) | Shows temperature (fetches if needed) |
| Long press | Force refresh |
| Hold the Glyph Button | Shows "feels like" temperature (dimmer) |
| Always-on (AOD) toy | Updates every minute, refetches every 15 min |

## How location → meteo.lt works
meteo.lt has no lookup-by-coordinates, so the app reverse-geocodes your position to
a town name, matches it against `GET /v1/places` (diacritics stripped, e.g.
Šiauliai → `siauliai`), picks the closest one when several villages share a name,
and falls back to the nearest major city. The place is cached and only re-resolved
after you move more than 5 km. Forecast: `GET /v1/places/{code}/forecasts/long-term`,
using the entry closest to now.

## Troubleshooting
- **Toy doesn't appear in the Glyph Toys manager** – reopen the app once after
  installing, then check again.
- **Matrix shows `--°`** – the fetch failed: check internet/location, then long-press
  to retry. Android Studio's *Logcat* filtered by `GlyphTemp` shows the reason.
- **Sync fails downloading the Glyph SDK** – download `glyph-matrix-sdk-2.0.aar` from
  [Nothing's GlyphMatrix-Developer-Kit](https://github.com/Nothing-Developer-Programme/GlyphMatrix-Developer-Kit)
  and put it in `app/libs/`.

## Project layout
| File | What it does |
|---|---|
| `app/src/main/java/.../TemperatureToyService.java` | The Glyph Toy: lifecycle, Glyph Button events, AOD |
| `app/src/main/java/.../MatrixRenderer.java` | Draws digits, degree sign and trend into the 25×25 frame (0–4095) |
| `app/src/main/java/.../MeteoClient.java` | meteo.lt API calls and place matching |
| `app/src/main/java/.../WeatherRepository.java` | Location, geocoding, caching |
| `app/src/main/java/.../MainActivity.java` | Setup screen |

## About the Glyph Matrix SDK
This app uses Nothing's **Glyph Matrix SDK**. Its license does not allow
redistribution, so the `.aar` is **not** in this repository. The build downloads it
automatically from
[Nothing's official repository](https://github.com/Nothing-Developer-Programme/GlyphMatrix-Developer-Kit)
(pinned version, SHA-256 checked) into `app/libs/`.
The SDK is subject to the
[Glyph SDK End User License Agreement](https://github.com/Nothing-Developer-Programme/GlyphMatrix-Developer-Kit/blob/main/LICENSE.md);
commercial use requires permission from Nothing.

The manifest uses the development key `NothingKey = test`. To publish the app on
Google Play, apply to Nothing for a real key.

## License
The source code in this repository is released under the [MIT License](LICENSE).
The Nothing Glyph Matrix SDK is not covered by it (see above).
