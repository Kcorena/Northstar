<img src="docs/northstar.svg" alt="" width="88" align="right">

# Northstar

[简体中文](README.md) · **English** · [Download APK](https://github.com/Kcorena/Northstar/releases/latest)

Northstar simulates location on an Android test device. Pick a point on the map, follow a route at a set speed, or switch to the app you're testing and steer with a floating joystick.

**Requires root and a 64-bit ARM device.** Android 16 is the primary test platform. The app currently uses Simplified Chinese.

## First run

Download the signed APK from [Releases](https://github.com/Kcorena/Northstar/releases). On launch, Northstar tries to start a paused session at the last saved position. Use a dedicated test device, as other apps may receive the simulated location.

1. Pick a point on the map or search for an address or `latitude, longitude`. Tap **传送到此处** to set the starting position.
2. Select a destination and tap **两点直达** to travel in a straight line. For a longer route, choose **多点规划** and add waypoints by tapping the map or searching. Use **撤销** to undo a stop and **开始** to start. Segments connect the points directly, without road routing.
3. The floating joystick appears by default when a session starts. If permission is missing, tap **开启摇杆** and allow the overlay. The outer ring sets the bearing, which stays fixed when you lift your finger. Tap the center to pause or resume. Set the speed on the main screen from 0.5 to 5.0 m/s in 0.5 m/s steps.
4. Tap the status row or swipe down on it to collapse the panel. Tap again or swipe up to bring the speed control back.
5. Tap **停止虚拟定位** to restore normal location updates. Pausing keeps the simulated position active. Closing the joystick only hides the overlay.

### Resizing the joystick

Tap the diagonal arrows above the dial. Use **−** and **+** to change the size in 10% steps from 80% to 160%. The circular arrow restores 100%. Tap **✓** to return to the toolbar. The size is saved automatically. Drag the six dots to reposition the joystick.

The white arrow shows the current heading. Only the green arc trails behind as you turn. [Compare all seven joystick prototypes](https://kcorena.github.io/Northstar-Motion/) in a browser.

The tick marks sway together when you move the dial, leaving your heading unchanged. The speed slider moves in 0.5 m/s steps. Pull past either end and release to see the track spring back. Speed stays at the limit of 0.5 or 5.0 m/s.

### Repeating a route

Start a route, then tap **循环设置** on the map. Enter a total from 1 to 999 or use the stepper. Each one-way traversal counts as one trip, including the current trip.

| Mode | Example route from A through B to C |
| --- | --- |
| 单程 · Once | A → B → C. This is the default. |
| 往返 · Alternate directions | Three trips follow A → B → C, then C → B → A, then A → B → C. |
| 重走 · Restart | Three trips follow A → B → C three times. Northstar jumps back to A after the first two trips. |

You can change the plan while moving or paused. The current leg continues from the same position. Steering stays locked until the route ends. To stop from another app, tap the red square above the joystick and confirm with the white checkmark. Tap × or wait eight seconds to cancel.

### Places and saved routes

Tap the map to drop a pin without moving the camera. Choosing a search result or a saved place moves the camera to it. The pin and crosshair buttons recenter the view on the selection and the simulated position respectively. Tap **传送到此处** to change the simulated position.

Tap the star to save a place or route. Open the bookmark next to search and tap a name to see it on the map. Expand a row with the arrow to rename a place (**重命名**) or edit a route’s name and repeat settings (**编辑**).

The route preview shows the one-way distance, point count and repeat settings. Tap the crosshair to fit the entire route again. **返回收藏** takes you back to your place in the list. Tap × to return to the map. Any current walk continues during preview. To switch routes, tap **开始路线**, then **传送并开始** to move to the start and begin walking.

Use **Northstar 备份** to transfer places, routes and repeat settings. GPX routes, GPX tracks and KML carry names and coordinates only. Import previews the counts, skips duplicates and saves GPX track segments separately. Exported coordinates are plain text.

## Installation and data

- The package ID is `com.kcorena.gpsjoystick`. Public releases have a dedicated signing key. If a local test build uses the same package ID, export your library first. Android cannot install an update signed with a different key.
- The map needs an internet connection. [MapLibre](https://maplibre.org/) renders the Positron basemap from [OpenFreeMap](https://openfreemap.org/), with data © [OpenStreetMap contributors](https://www.openstreetmap.org/copyright). Typing matches saved places immediately. After a 220 ms pause, Android’s geocoder supplies suggestions where available and may send the query over the network. The keyboard search key submits a separate search to [Nominatim](https://nominatim.openstreetmap.org/). Coordinates are parsed locally.
- Northstar uses location permission to read the actual position, root to run the location service, and overlay permission for the floating joystick. Support varies across Android builds.

## Roadmap

Editing and reusing longer routes comes first. These plans may change as we test on more devices.

- **Route editing** — Drag waypoints, reorder stops, undo changes, and preview distance and travel time.
- **Location diagnostics** — Show the last successful location update, root access and service status.
- **English UI** — Start with the map, joystick and saved routes.

## Source guide

| Path | Contents |
| --- | --- |
| [android-app](android-app/src/main/java/com/kcorena/gpsjoystick) | Map, overlay controls, route engine and location service |
| [Tests](android-app/src/test/java/com/kcorena/gpsjoystick) | Route movement, backups and daemon protocol |
| [gradle](gradle/wrapper) | Gradle wrapper and distribution settings |
| [scripts](scripts) | APK signing and release script |
| [docs](docs/releases) | Release notes by version |

## Build from source

Install JDK 21 and Android SDK 37. Set `ANDROID_HOME` or specify `sdk.dir` in a local `local.properties` file.

```sh
./gradlew :android-app:testDebugUnitTest :android-app:assembleDebug
```

On Windows, use `.\gradlew.bat`. The debug APK is written to `android-app/build/outputs/apk/debug/android-app-debug.apk`. The release signing key stays outside the repository.

[Release notes](https://github.com/Kcorena/Northstar/releases) · [Report an issue](https://github.com/Kcorena/Northstar/issues)
