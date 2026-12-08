# Glyph Temperature – Nothing Phone (3) Glyph Toy

Shows the current air temperature at your location on the 25×25 Glyph Matrix,
using the Lithuanian Hydrometeorological Service API (https://api.meteo.lt/v1/).

```
        -12°            big number = current temperature
      ‾‾‾‾\__/‾‾       dim line underneath = next 12 hours (bright dot = now)
```

## Build & install
1. Open this folder in Android Studio (it will download the Android SDK / AGP).
2. Enable USB debugging on the phone, connect it, press **Run**.
   (or: `./gradlew installDebug`)
3. Open the **Glyph Temperature** app:
   - tap **Allow location**, then choose **Allow all the time**
   - tap **Test: fetch temperature now** to check it works
   - tap **Open Glyph Toys manager** and add **Temperature**
4. Press the Glyph Button on the back to cycle to the toy.

## Controls
| Action | Result |
|---|---|
| Short press (cycle to toy) | Shows temperature (fetches if needed) |
| Long press | Force refresh |
| Hold the Glyph Button | Shows "feels like" temperature (dimmer) |
| Always-on (AOD) toy | Updates every minute, refetches every 15 min |

## How location → meteo.lt works
meteo.lt has no lookup-by-coordinates, so the app reverse-geocodes your position to a town name,
matches it against `GET /v1/places` (diacritics stripped, e.g. Šiauliai → `siauliai`), picks the
closest one when several villages share a name, and falls back to the nearest major city.
The place is cached and only re-resolved after you move > 5 km.
Forecast: `GET /v1/places/{code}/forecasts/long-term`, entry closest to now.

**Note:** meteo.lt only covers Lithuania. Outside Lithuania you'll get the nearest Lithuanian city.

## Files
- `TemperatureToyService.java` – the Glyph Toy (lifecycle, Glyph Button events, AOD)
- `MatrixRenderer.java` – draws digits / degree sign / trend into the raw 25×25 frame (0–4095)
- `MeteoClient.java` – meteo.lt API calls + place matching
- `WeatherRepository.java` – location, geocoding, caching
- `MainActivity.java` – setup screen
- `app/libs/glyph-matrix-sdk-2.0.aar` – official Nothing Glyph Matrix SDK

`NothingKey` is set to `test` in the manifest, which is fine for your own phone.
Apply for a real key from Nothing if you want to publish it.
