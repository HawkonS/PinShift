# Architecture

PinShift is a native Android application written in Kotlin and Jetpack Compose.

## Modules

- `core/` — pure Kotlin models and logic: WGS-84 / GCJ-02 / BD-09 conversion,
  coordinate parsing, local movement and offset math, history retention rules,
  and settings clamping. Covered by JVM unit tests.
- `app/` — Android UI, persistence, foreground location service, map adapters
  and the system overlay.

## Runtime flow

1. The user selects a place from the map, a search, a coordinate entry or
   history. Places are stored in WGS-84; map adapters convert at their boundary.
2. Starting a simulation asks for location permission and verifies that the user
   has selected 移点 as the mock-location app in Developer options.
3. `MockLocationRuntime` adds Android test providers for GPS, NETWORK and (on
   Android 12+) FUSED. It clears stale test providers from an interrupted
   session, writes a `Location` to every active provider each tick, and steps
   the point with `GeoMath.advance` when the floating joystick is held or
   direction-locked after resting on a direction for about 0.3 s (tiny touch
   jitter does not restart the hold). A fresh touch clears the old lock and
   starts a new drag; releasing without re-locking recenters it, and
   double-tapping also clears and recenters.
   `MockLocationService` keeps the process alive and exposes a notification
   with a stop action, and stops the simulation when the screen turns off.
   Stopping removes every test provider so the system's real providers are
   restored. If cleanup cannot run because the mock-location grant was
   revoked, the failure is reported and retried when the app returns to the
   foreground; a persisted session marker also triggers cleanup on the next
   app start after an unexpected process death.
4. The floating panel is a `ComposeView` added directly to `WindowManager` with
   `TYPE_APPLICATION_OVERLAY`. It shares the same runtime state as the Activity.
   The collapsed capsule and expanded panel share a 24dp light neutral
   surface (white capsule, pale round action buttons and joystick pad). Accent
   colours come from the current PinShift theme: the start/stop circle uses
   the app primary/running colours, while the plus button uses a pale
   neutral. The window alpha stays 1: the user's opacity is applied to
   the capsule background and to a separate content layer. The ComposeView
   stays attached for the lifetime of the window; expanding, collapsing and
   switching speeds are in-place Compose state updates. The transient
   expansion/speed-list state lives in `OverlayUiState`, and the runtime
   keeps joystick state.
5. Settings, history and the current selection are stored only in app-private
   storage with no account or backend service.

## Map plugins

Map functionality is defined by `MapPlugin` in `app/src/main/java/tech/hawkon/pinshift/map/MapPlugin.kt`:
availability, keyword search, reverse geocoding and a Compose map surface.
`MapRegistry` is the only place the UI looks up the selected provider.

- `BaiduMapPlugin` wraps the official Baidu Map Android SDK 9.0.4 search,
  geocoder and `MapView` APIs. SDK initialization is postponed until the user
  has accepted the User Agreement (including its privacy terms) and supplied an AK. The AK is stored in
  app-private preferences and can be cleared.
- `CoordinatesMapPlugin` is the offline fallback. It draws a local grid and
  keeps coordinate input, history and simulated location available with no
  network or credentials.

To add another provider, implement `MapPlugin`, register an instance in
`MapRegistry.all`, and add its title/summary string resources. The rest of the
app does not need to change.

## Permissions

- Location: required to write test-provider locations and read diagnostics.
- Mock location: granted only by selecting PinShift in Developer options; the
  app never attempts to bypass this.
- Overlay: `SYSTEM_ALERT_WINDOW`, requested by the user from system settings.
- Foreground service and notifications: keeps a simulation running and offers
  an immediate stop action.
- Network: used by the Baidu map provider when it is active, and by GitHub only when the user explicitly starts an update check or download.

## Verification

```bash
./gradlew --no-daemon --no-configuration-cache :core:test :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleRelease
```

Unit tests cover coordinate conversion/parsing, local movement math, history
retention and settings validation. Device testing is still required for
mock-location permission flows, OEM background restrictions, map AK behaviour
and overlay gestures; see [CONTRIBUTING.md](../CONTRIBUTING.md).
