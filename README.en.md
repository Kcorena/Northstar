![Northstar · Mock Location for Android](docs/media/banner.en.png)

[**Download APK**](https://github.com/Kcorena/Northstar/releases/latest) · [简体中文](README.md) · [Build from source](#build-from-source) · [Report an issue](https://github.com/Kcorena/Northstar/issues)

[![Latest release](https://img.shields.io/github/v/release/Kcorena/Northstar?label=APK&color=08785F)](https://github.com/Kcorena/Northstar/releases/latest) ![Android 9+](https://img.shields.io/badge/Android-9%2B-17564B) ![ARM64](https://img.shields.io/badge/ABI-arm64--v8a-17564B) ![Root optional](https://img.shields.io/badge/Root-optional-164655)

**Northstar** is a mock location app for Android. Pick a spot on the map to set your phone’s location. Start moving, turn the floating joystick to choose a heading, then lift your thumb. Northstar keeps going until you pause or turn again. You can also draw a route and follow it while using another app.

**Android 9 or later · ARM64 · Root optional.** On first launch, Northstar suggests a location mode based on your phone’s current setup.

<table>
  <tr>
    <th width="33%">Joystick gestures</th>
    <th width="33%">Search and teleport</th>
    <th width="33%">Draw a route</th>
  </tr>
  <tr>
    <td align="center"><a href="docs/media/en/joystick.gif"><img src="docs/media/en/joystick.gif" width="280" alt="Pull the center, steer with the ring and drag the handle to move the dial"></a></td>
    <td align="center"><a href="docs/media/en/teleport.gif"><img src="docs/media/en/teleport.gif" width="280" alt="Find Darling Harbour, confirm the jump, then stop the session"></a></td>
    <td align="center"><a href="docs/media/en/multistop.gif"><img src="docs/media/en/multistop.gif" width="280" alt="Add stops along Darling Harbour, undo a point and place it again"></a></td>
  </tr>
  <tr>
    <th width="33%">Reverse or restart</th>
    <th width="33%">Save a place</th>
    <th width="33%">Adjust speed</th>
  </tr>
  <tr>
    <td align="center"><a href="docs/media/en/repeat.gif"><img src="docs/media/en/repeat.gif" width="280" alt="Compare repeat modes and apply four alternating passes"></a></td>
    <td align="center"><a href="docs/media/en/favorites.gif"><img src="docs/media/en/favorites.gif" width="280" alt="Star a place, then reopen it from Favorites"></a></td>
    <td align="center"><a href="docs/media/en/speed.gif"><img src="docs/media/en/speed.gif" width="280" alt="Drag the slider to change speed in 0.5 m/s steps"></a></td>
  </tr>
</table>

Select any GIF to view it on its own. These locally rendered demos use the 0.3.18 UI, a static map of Sydney and sample search results. The wait for a location fix is omitted.

**Screenshots** · [Joystick](docs/media/en/map.png) · [Selected place](docs/media/en/pin.png) · [Device location](docs/media/en/device.png) · [Route preview](docs/media/en/route.png) · [Favorites](docs/media/en/library.png) · [Repeat](docs/media/en/repeat.png) · [Settings](docs/media/en/settings.png) · [Map credits](#installation-and-data)

## Getting started

Install the APK from [Releases](https://github.com/Kcorena/Northstar/releases/latest). Choose a mode on first launch or tap **Set up later** to browse the map. Open **Settings → Location mode** from the gear on the map to check again.

- **Android · No root** is the default for new installs. Tap [Developer options](https://developer.android.com/studio/debug/dev-options). On supported phones, Settings scrolls to **Select mock location app** and highlights it. If you don’t see it, scroll down to **Location**. Tap the row, choose **Northstar**, then return to check access. To enable Developer options, tap **Build number** seven times under **About phone**. Some apps ignore mock locations.
- **Root** runs a separate location service on rooted phones. Northstar suggests this mode if it finds an executable `su` and Android mock access is still off. The check never runs `su` or requests access. Select Root and start a session to request access.

Stop the current session before switching modes. Changing the mode or returning from Settings won’t start a session. On the map, tap **Start session** and grant foreground location access. Each new session starts paused at the phone’s current position. Once you stop a session, reopening Northstar won’t restart it. Allow it to display over other apps to use the floating joystick.

**Settings** · Tap the gear beside the bookmark to change languages, check overlay access, open Android’s app info screen or view the release notes and GitHub project.

Under **Language**, choose **System default**, **English** or **简体中文**. Northstar uses the first supported language in your device preferences and falls back to English. Address searches prefer your chosen language. Map labels depend on the map provider.

| To… | In the app |
| --- | --- |
| Stay in one place | Tap the map, search for an address or enter `latitude, longitude`. Tap **Teleport here** and confirm. Dropping a pin alone leaves your location unchanged. |
| Steer by hand | Turn the outer ring to aim the white arrow. Tap the center to start or pause. The map screen has a speed slider from 0.5 to 5.0 m/s in 0.5 m/s steps. |
| Walk to a point | Pick a destination and tap **Go direct** to walk from your current virtual position. |
| Add stops | Pick the first stop and tap **Plan route**. Tap the map or search to add points. **Undo** removes the last point. Tap **Start** when you’re ready to walk. |
| Reset the starting point | Confirm the green return arrow on the right. The walk ends and the map glides to the phone’s newly acquired position. The mock location session stays active. |
| Stop mock location | Tap **Stop session**. The map glides back to your phone’s position. The blue arrow indicates that the session has ended. Tap **My location** at the bottom to refresh and recenter. |

> Other apps may receive the virtual location. Pausing holds your position. Hiding the joystick only hides the controls.

### Floating joystick

Drag the six dots to move the joystick. Tap the diagonal arrows to resize it, then use **−** or **+** to adjust the size from 80% to 160% in 10% steps. The circular arrow restores 100%. Tap **✓** to return to the toolbar. Northstar remembers the size.

Tap the status row or swipe down to hide the speed controls. Tap again or swipe up to bring them back.

### Routes and repeats

Northstar connects waypoints with straight lines. To follow a street, add points at turns or import an existing GPX track.

Open **Repeat** on the route card while moving or paused. **Each direction counts as one pass.** Choose 1–999 passes, including the current one. Changing the count keeps your place.

To set this up before you start, open **Favorites → Routes**, tap the arrow beside a route and choose **Edit**. The mode buttons adjust to fit larger text. [See the Repeat dialog in 0.3.18](docs/media/en/repeat.png)

| Mode | Example route A → B → C |
| --- | --- |
| Once (default) | Stop at C. |
| Reverse, 3 passes | Walk from A through B to C, retrace the route to A, then walk to C again. |
| Restart, 3 passes | Follow A → B → C three times. Jump back to A after the first two passes. |

Tap the joystick center to pause or resume a route. The ring stays locked even when paused. To steer again, tap **End route** on the map, or tap the red square above the joystick and confirm with the white checkmark. Tap × or wait eight seconds to cancel.

### Places and saved routes

- **Drop a pin.** Tapping the map leaves the view in place. Search results and saved places center the pin above the bottom panel. A teleport folds the pin into a dot and zooms to street level even if the previous position is off screen. At close range the camera pulls back slightly and returns to your chosen scale.
- **Recenter the map.** The pin and crosshair buttons center the map on your selection and your virtual position respectively. Neither changes your location.
- **Save a place or route.** Tap the star to save, then the bookmark beside search to open your library. Expand a row to rename a place (**Rename**) or edit a route’s name and repeat settings (**Edit**).
- **Preview a route.** Tap a saved route to see its one-way distance, point count and repeat settings. Your current walk continues. Tap the crosshair to fit the route, **Favorites** to return to the list or × to return to the map. To switch routes, tap **Start route** and confirm **Teleport and start**.

### Import and export

All four formats work in both directions. Use **Northstar backup** to keep places, routes and repeat settings when switching phones. Choose **GPX routes, GPX tracks or KML** to exchange names and coordinates with other apps.

Northstar previews the counts before import, skips duplicates and saves each segment of a GPX track separately. Exported files contain plain-text coordinates. Check them before sharing.

## Installation and data

- The package ID is `com.kcorena.gpsjoystick`. Public releases have a dedicated signing key. If a local test build uses the same package ID, export your library first. Android cannot install an update signed with a different key.
- The map needs an internet connection. [MapLibre](https://maplibre.org/) renders the Positron basemap from [OpenFreeMap](https://openfreemap.org/), with data © [OpenStreetMap contributors](https://www.openstreetmap.org/copyright). Typing matches saved places immediately. After a 220 ms pause, Android’s geocoder supplies suggestions where available and may send the query over the network. The keyboard search key submits a separate search to [Nominatim](https://nominatim.openstreetmap.org/). Coordinates are parsed locally.
- Only Root mode requests root access. The floating joystick needs overlay permission in either mode. Starting from the phone’s position requires foreground location access. Precise access enables satellite fixes. The starting point becomes the locally stored virtual position. Viewing the area requests the corresponding map tiles.
- During a reset, Northstar briefly releases the system providers for a fresh fix. Other apps may receive the phone’s position. If no fix arrives, the virtual point stays where it was and movement remains paused.
- No-root mode removes its GPS and network test providers on stop. If access was revoked during a session, reselect Northstar in Developer options and tap **Retry stop**. Root mode also checks the system provider status. Other apps may still show an old position. If the phone keeps reporting the last simulated point, Northstar waits for a new fix. The blue dot shows a device reading and cannot confirm that other apps have updated.

## Roadmap

Editing and reusing longer routes comes first. The following features are still in planning.

- **Route editing** — Drag waypoints, reorder stops, undo changes, and preview distance and travel time.
- **Location diagnostics** — Show the last successful location update, root access and service status.

## Source guide

| Path | Contents |
| --- | --- |
| [android-app](android-app/src/main/java/com/kcorena/gpsjoystick) | Map, overlay controls, route engine and location service |
| [Tests](android-app/src/test/java/com/kcorena/gpsjoystick) | Route movement, backups and daemon protocol |
| [gradle](gradle/wrapper) | Gradle wrapper and distribution settings |
| [scripts](scripts) | APK signing and release script |
| [docs](docs/releases) | Release notes by version |

[Try eight joystick and slider prototypes in your browser](https://kcorena.github.io/Northstar-Motion/).

## Build from source

Install JDK 21 and Android SDK 37. Set `ANDROID_HOME` or specify `sdk.dir` in a local `local.properties` file.

```sh
./gradlew :android-app:testDebugUnitTest :android-app:assembleDebug
```

On Windows, use `.\gradlew.bat`. The debug APK is written to `android-app/build/outputs/apk/debug/android-app-debug.apk`. The release signing key stays outside the repository.

[Release notes](https://github.com/Kcorena/Northstar/releases) · [Report an issue](https://github.com/Kcorena/Northstar/issues)
