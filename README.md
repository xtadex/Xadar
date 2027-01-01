# Xadar

Android app that marks the planes and ships around you on the live camera picture.

- Blue circle: plane. Red circle: ship. Each is drawn a little larger than the
  object looks, so nearer means bigger.
- An arrow at the edge of the screen shows which way to turn for anything out of view.
- Each marker has the type, route and distance, plus altitude for planes.
- **Stars** draws the stars and all 88 constellations above the horizon, placed the same way as planes.
- Tapping a plane, ship, star or constellation name searches for it on Google in the default browser.
- Settings: ranges, number of markers, arrows, units, what the star view shows, and updates.

## Build

Needs JDK 17 or newer and the Android SDK (platform 37.2). Set `sdk.dir` in `local.properties`, then:

    gradlew testDebugUnitTest assembleDebug

The app is written to `app/build/outputs/apk/debug/app-debug.apk`. It runs on Android 8 and newer.

For a release, commit and push to `main`, then:

    bash scripts/release.sh v1.1.0 notes.md

This tests, builds and signs the app with the key named in `keystore.properties`, then publishes it as a
GitHub release. Installed copies look for a newer release every time they are opened and announce it over the whole
screen until it is installed. Pre-releases are not offered. The version comes from
the tag. Commit the `scripts/release-cert.sha256` the first release creates. Neither the key nor
`keystore.properties` is in git, so back both up: without them, no update can be installed over the app.
`scripts/signing-lineage` lets copies of the 1.1.0 test build, signed with another key, update directly on
Android 9 and newer. It needs `old-test.jks` next to the release key, so back that up as well.

## Data

| What | Where from | Key |
|---|---|---|
| Planes | adsb.fi, with adsb.lol as backup | none |
| Flight routes | adsbdb.com | none |
| Ships | Open Waters AIS | none |
| Stars | HYG database (CC BY-SA 4.0), in the app | none |
| Constellation lines | Stellarium "western" sky culture (CC BY-SA), in the app | none |

These are free for personal use; check each service's terms before publishing or selling the app.
`assets/sky.json` is made from the last two by `scripts/build-sky.py` and stays under CC BY-SA.
Only a position rounded to about 1 km is sent.

## What counts as visible

Planes within 20 km and ships within 15 km, above the horizon for your height (Earth's curve
included) and at least five arc minutes across, which is about what people notice with the naked
eye. That limits light aircraft to about 7 km. The ranges can be changed in Settings; the defaults are in
`settings/Settings.kt`. Hills, buildings and weather are not
considered. Ships are assumed to be at sea level, so on rivers and lakes well above sea level
their markers sit too low. At most 25 planes and 25 ships are drawn, the largest-looking first.

## Code

- `geo/`: distances, horizon, and turning directions into screen positions
- `data/`: the online services and the visibility rules
- `sensor/`: phone orientation and location
- `sky/`: star catalogue, and where each star is at a given place and time
- `settings/`: what the user can change
- `update/`: in-app updates from GitHub releases
- `ui/`: camera picture, marker placement and drawing; new screens use the TimaUI colours in `ui/Tima.kt`
  and the liquid glass in `ui/Glass.kt`, made with [Backdrop](https://github.com/Kyant0/AndroidLiquidGlass)
  (Apache License 2.0). Blur needs Android 12 and bent edges Android 13; older phones get solid panels.
