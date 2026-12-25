# TelstraPP

A personal Android payphone finder built around the Telstra payphone location endpoint.

## Planned features

- Search by suburb, postcode, street address, or the device's current location.
- Choose a search radius and load additional result pages.
- Search locally cached records by telephone number (FNN or CLI), address, or cabinet ID.
- Keep previously retrieved payphones available offline.
- Optionally identify eligible incoming caller IDs with a five-second heads-up notification.
- Open a payphone location in the device's map application.

## Privacy

- No account, analytics, advertising, or application backend.
- Payphone results are stored locally on the device.
- Location is used only when the user explicitly requests a current-location search.
- Typed address or postcode searches are resolved through Android's Geocoder; entering raw latitude/longitude avoids geocoding.

## API

The first implementation uses the endpoint observed in the Telstra payphone finder:

`POST /tcom-ext/v1/geo/payphones/list`

The app sends the `source: tcom` header and geographic search parameters. The endpoint is geographic rather than a phone-number search API. Phone lookup therefore checks the exact local FNN/CLI index first; on a cache miss, it uses the ACMA Telecommunications Numbering Plan 2025 geographic prefix schedule to prioritise likely regional Telstra location searches, then verifies the complete number against returned FNN/CLI values. Results are cached for later offline lookups. Prefix routing is only a search hint: it does not identify an exchange building, guarantee the service's physical location, or guarantee complete coverage from the sampled 20 km search circles.

## Build

Open the project in Android Studio, or build with Gradle 8.9 and JDK 17:

```bash
gradle assembleDebug
```

The debug APK is generated at `app/build/outputs/apk/debug/app-debug.apk`.


## Incoming-call alerts

On Android 10 and later, the user can optionally select TelstraPP as the device's call-screening app. The service allows each incoming call immediately and performs an exact match against locally cached FNN/CLI numbers on an I/O thread. It never blocks, rejects, or silences calls. A high-importance notification is posted with a five-second timeout.

The current Telstra endpoint is location-and-radius based, not a reverse phone-number search endpoint. Incoming-call matching remains an exact lookup against the on-device Room cache so call screening never waits on network requests. Online phone-number searches can populate the cache by searching ACMA-prioritised geographic areas; the optional regional sweep can broaden offline coverage. A visible number without a cache match is reported as "No payphone match found". A missing caller ID is reported as "This is a private phone number".

Android limits what a call-screening service receives: calls in Contacts are not passed without Contacts permission, and calls with restricted, unknown, unavailable, or payphone presentation may not be delivered to the service at all. Consequently, no third-party notification can be guaranteed for every private or unknown call. The call-screening role is optional and may replace another caller-ID/spam-screening app selected in Android settings. Notifications also require notification permission and an enabled high-importance channel.
