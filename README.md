# Xadar

Android app that marks the planes and ships around you on the live camera picture.

- Blue circle: plane. Red circle: ship. Each is drawn a little larger than the
  object looks, so nearer means bigger.
- An arrow at the edge of the screen shows which way to turn for anything out of view.
- Each marker has the type, route and distance, plus altitude for planes.

## Build

Needs JDK 17 or newer and the Android SDK (platform 37.2). Set `sdk.dir` in `local.properties`, then:

    gradlew testDebugUnitTest assembleDebug

The app is written to `app/build/outputs/apk/debug/app-debug.apk`. It runs on Android 8 and newer.

For a release, raise `versionCode` and `versionName` in `app/build.gradle.kts`, then:

    gradlew assembleRelease

This writes `app/build/outputs/apk/release/app-release.apk`, signed with the key in `keystore/`
using the passwords in `keystore.properties`. Neither is in git, so back both up: without them,
no update can be installed over the app.

## Data

| What | Where from | Key |
|---|---|---|
| Planes | adsb.fi, with adsb.lol as backup | none |
| Flight routes | adsbdb.com | none |
| Ships | Open Waters AIS | none |

These are free for personal use; check each service's terms before publishing or selling the app.
Only a position rounded to about 1 km is sent.

## What counts as visible

Planes within 20 km and ships within 15 km, above the horizon for your height (Earth's curve
included) and at least five arc minutes across, which is about what people notice with the naked
eye. That limits light aircraft to about 7 km. The ranges are in `data/Models.kt`. Hills, buildings and weather are not
considered. Ships are assumed to be at sea level, so on rivers and lakes well above sea level
their markers sit too low. At most 25 planes and 25 ships are drawn, the largest-looking first.

## Code

- `geo/`: distances, horizon, and turning directions into screen positions
- `data/`: the online services and the visibility rules
- `sensor/`: phone orientation and location
- `ui/`: camera picture, marker placement and drawing
