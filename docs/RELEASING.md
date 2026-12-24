# Releasing

## Signing

Debug builds use the default Android debug keystore. Release builds use
`keystore.properties` in the repository root when present:

```properties
storeFile=keystore/pinshift-release.jks
storePassword=…
keyAlias=pinshift
keyPassword=…
```

See `docs/examples/keystore.properties.example`. Never commit the keystore,
the properties file or passwords. `keystore.properties`, `*.jks`, `*.keystore`
and `*.p12` are ignored by Git.

The `dev` build type is a non-debuggable, minified variant of `release` with a
`-dev` version name suffix. Build it with `:app:assembleDev` and sign the
unsigned output with the release key if needed. Dev packages must come from
`app-dev*.apk`; never re-sign the debuggable `debug` APK for distribution.

If you are updating an installation of an earlier PinShift build, Android only
accepts the update when the application ID and signing certificate match.
Either sign with your existing release key or ask users to uninstall the old
app first (which removes its local data).

## Build and checks

```bash
./gradlew --no-daemon --no-configuration-cache \
  :core:test :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleRelease
```

The debug APK is written to `app/build/outputs/apk/debug/`. Release output is
unsigned when no `keystore.properties` is configured. Dev output is written to
`app/build/outputs/apk/dev/`.

## Before publishing

1. Test on physical devices across the minimum Android version and at least one
   recent Android release: start/stop, test-provider cleanup, notification stop,
   overlay permission and rotation, coordinate systems, and history retention.
2. If using the Baidu provider, confirm your own AK's package name and signing
   SHA1 match the build (the in-app information card shows the current values)
   and that your Baidu platform agreement permits distribution.
3. Bump the three-part `versionName`; keep `versionCode` consistent with it
   (currently `MAJOR * 1,000,000 + MINOR * 1,000 + PATCH`).
4. Keep the README, in-app third-party notice and `docs/THIRD_PARTY_NOTICES.md`
   accurate.
5. Confirm the AGPL-3.0-only source availability and license notices are
   included with any binary distribution.
