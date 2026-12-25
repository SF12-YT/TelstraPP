# TelstraPP

A personal Android payphone finder built around the Telstra payphone location endpoint.

## Planned features

- Search by suburb, postcode, street address, or the device's current location.
- Choose a search radius and load additional result pages.
- Search locally cached records by telephone number (FNN or CLI), address, or cabinet ID.
- Keep previously retrieved payphones available offline.
- Open a payphone location in the device's map application.

## Privacy

- No account, analytics, advertising, or application backend.
- Payphone results are stored locally on the device.
- Location is used only when the user explicitly requests a current-location search.
- Typed address or postcode searches are resolved through Android's Geocoder; entering raw latitude/longitude avoids geocoding.

## API

The first implementation uses the endpoint observed in the Telstra payphone finder:

`POST /tcom-ext/v1/geo/payphones/list`

The app sends the `source: tcom` header and geographic search parameters. The endpoint is not documented as a phone-number search API, so reverse number lookup searches the app's locally cached results.

## Build

Open the project in Android Studio, or build with Gradle 8.9 and JDK 17:

```bash
gradle assembleDebug
```

The debug APK is generated at `app/build/outputs/apk/debug/app-debug.apk`.
