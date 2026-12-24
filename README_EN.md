# PinShift

<p align="center">
  <img src="./docs/pinshift-logo.svg" height="112" alt="PinShift icon" />
</p>

<p align="center">
  A root-free mock-location and diagnostics tool for Android 8.0+
</p>

<p align="center">
  <a href="./README.md">中文</a> ·
  English
</p>

<p align="center">
  <a href="https://github.com/HawkonS/PinShift/actions/workflows/build.yml"><img src="https://github.com/HawkonS/PinShift/actions/workflows/build.yml/badge.svg" alt="Build Check" /></a>
  <img src="https://img.shields.io/badge/Android-8.0%2B-1F8DD6.svg" alt="Android 8.0+" />
  <img src="https://img.shields.io/badge/Kotlin-2.1.20-1F8DD6.svg" alt="Kotlin" />
  <img src="https://img.shields.io/badge/license-AGPL--3.0--only-1F8DD6.svg" alt="License: AGPL-3.0-only" />
</p>

## Introduction

PinShift is a native Android mock-location tool for development, testing, learning and authorised scenarios. It is written in Kotlin with Jetpack Compose, requires no root, ships no shared map key and operates no backend service. This repository is a brand-new home for PinShift 2.0. PinShift 1.0 has been retired; to request the legacy version, contact the maintainers at [pinshift@mail.hawkon.tech](mailto:pinshift@mail.hawkon.tech).

## Features

- Pick locations on Baidu Maps, search places, reverse geocode, or enter BD09 / WGS-84 coordinates; switch between Baidu Maps and offline coordinate mode.
- Publish mock fixes through the GPS, NETWORK and (on Android 12+) FUSED test providers, with a foreground service and a stop action in the notification.
- Use a floating joystick with speed presets and direction lock, with a 3-2-1 countdown before starting.
- Keep place history for locations actually simulated and search history for searched keywords, on-device, with favourites, retention limits, per-item deletion and optional random offset.
- Inspect location permissions and providers, read the in-app usage guide, and adjust speed, altitude, offset, theme and overlay opacity.
- Check for the latest stable GitHub release from Settings, read its notes, download and verify the APK, then open the system installer.

## Quick start

1. Install an Android 8.0+ APK (build it from source or download one after a release is published) and accept the User Agreement on first launch.
2. In Developer options, select PinShift as the mock-location app, and grant precise location, overlay (when needed) and notification permissions.
3. Choose a location: add your own AK and search or pick on Baidu Maps, or switch to Coordinate mode and enter coordinates or select from history.
4. With a location selected, tap the blue play button to start. Stop from the main screen, the floating panel or the notification.

Create an Android SDK application on the [Baidu Maps Platform](https://lbsyun.baidu.com/) to request an AK; the package name and signing SHA1 are shown in the app's Map settings. No AK is bundled with the app, and coordinate mode remains available without one.

## Development

Requires JDK 17, Android SDK Platform 35 and Build Tools 35. Point `ANDROID_HOME` or the untracked `local.properties` `sdk.dir` at the Android SDK.

```bash
export JAVA_HOME=/path/to/jdk17
./gradlew --no-daemon --no-configuration-cache :core:test :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleRelease
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`. See [ARCHITECTURE.md](./docs/ARCHITECTURE.md) for modules and implementation, and [RELEASING.md](./docs/RELEASING.md) for signing and release steps.

## Safety

- Locations, searches and settings stay in app-private storage, and system backup is disabled.
- Mock locations come from Android test providers; the app does not use root, an accessibility service or Shizuku.
- The Baidu Maps SDK is initialised only after the User Agreement is accepted and an AK is entered; map requests are subject to Baidu Maps Platform terms and privacy policy.
- Third-party apps may still detect or reject mock locations. Use the app only on devices and in environments you own or are authorised to test.

## Contributing

Issues and pull requests are welcome. See [CONTRIBUTING.md](./CONTRIBUTING.md) for development, commit and validation conventions. Never commit `keystore.properties`, signing files, `local.properties`, APKs or map AK values.

## License

This project is distributed under the [GNU Affero General Public License v3.0 only](./LICENSE) (`AGPL-3.0-only`).

Third-party components such as the Baidu Map Android SDK remain under their own licenses or terms; see [docs/THIRD_PARTY_NOTICES.md](./docs/THIRD_PARTY_NOTICES.md).
