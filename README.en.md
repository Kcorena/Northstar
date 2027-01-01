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

### Routes and joystick

Pressing a round button expands its outline and shrinks the icon. Steering lengthens the green arc and enlarges the arrow while the dial stays still. Dragging the handle sends a small ripple through the dial. The speed thumb grows taller on touch. The dial folds into a confirmation bar when you tap the stop button. It expands again when you confirm or cancel. With system animations off, controls switch instantly.

The map follows the simulated position while walking. A fading cone and chevron show the heading on a north-up map. Drag the six-dot handle to move the joystick, or tap the arrow to return to the map.

Pause, resume or end a route beside the route summary. In another app, tap the joystick center to pause or resume and the red square above it to request a stop. Tap the white checkmark on the red button to end the route. Tap the cross on the left or wait eight seconds to leave the route running or paused as before. The ring ignores direction changes and provides no haptics throughout a route, including pauses. Ending a route or reaching the destination holds the last position and restores manual steering.

### Pins and favorites

Tap the map to grow a pin from its tip without moving the view. Selecting a search result or saved place pans to a nearby point or zooms out and back in for a distant one. The pin appears as the camera settles. The pin button centers the last selected point. The crosshair returns the view to your simulated position. Both ask for confirmation and only move the camera. To change your simulated position, tap **传送到此处** on the point panel and confirm the coordinates and distance. The curved arrow restores your real position after confirmation.

Tap the star to save a place or route. Open **我的收藏** from the bookmark beside search. Filter by name or sort by name or saved order in either direction. **导入** (import) and **导出** (export) support all four formats below. Select a file, check the detected format and counts, then tap **确认导入** to merge it into your library. Duplicates and history are skipped.

| Format | Contents |
| --- | --- |
| Northstar backup | All saved places and routes. Compatible plain JSON favorites can also be imported |
| GPX route | Waypoints and ordered routes |
| GPX track | Waypoints and one track per route |
| KML | Points and lines |

GPX and KML exchange names and coordinates. Elevations and timestamps are omitted. GPX track segments are imported separately. Keep exported files private as they contain plain-text coordinates.

## Installation and data

- The package ID is `com.kcorena.gpsjoystick`. Public releases have a dedicated signing key. If a local test build uses the same package ID, export your library first. Android cannot install an update signed with a different key.
- The map needs an internet connection. [MapLibre](https://maplibre.org/) renders the Positron basemap from [OpenFreeMap](https://openfreemap.org/), with data © [OpenStreetMap contributors](https://www.openstreetmap.org/copyright). Typing matches saved places immediately. After a 220 ms pause, Android’s geocoder supplies suggestions where available and may send the query over the network. The keyboard search key submits a separate search to [Nominatim](https://nominatim.openstreetmap.org/). Coordinates are parsed locally.
- Northstar uses location permission to read the actual position, root to run the location service, and overlay permission for the floating joystick. Support varies across Android builds.

## Roadmap

Editing and reusing longer routes comes first. These plans may change as we test on more devices.

- **Route editing** — Drag waypoints, reorder stops, undo changes, and preview distance and travel time.
- **Location diagnostics** — Show the last successful location update, root access and service status.
- **English UI** — Start with the map, joystick and saved routes.

## Build from source

Install JDK 21 and Android SDK 37. Set `ANDROID_HOME` or specify `sdk.dir` in a local `local.properties` file.

```sh
./gradlew :android-app:testDebugUnitTest :android-app:assembleDebug
```

On Windows, use `.\gradlew.bat`. The debug APK is written to `android-app/build/outputs/apk/debug/android-app-debug.apk`. The release signing key stays outside the repository.

[Release notes](https://github.com/Kcorena/Northstar/releases) · [Report an issue](https://github.com/Kcorena/Northstar/issues)
