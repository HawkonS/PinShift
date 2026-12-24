# Third-Party Notices

PinShift is licensed under GNU AGPL-3.0-only (see [LICENSE](../LICENSE)).
The following third-party components are used by the application. Each remains
under its own license or service terms; nothing here relicenses those components.

## Runtime components

| Component | Version | Provider / terms |
| --- | --- | --- |
| AndroidX Core, Activity, Lifecycle, SavedState | See `app/build.gradle.kts` | Android Open Source Project, Apache License 2.0 |
| Jetpack Compose (UI, Foundation, Material 3, Material Icons) | Compose BOM 2025.05.01 | Android Open Source Project, Apache License 2.0 |
| Kotlin standard library, kotlinx.coroutines, kotlinx.serialization | See Gradle files | JetBrains, Apache License 2.0 |
| Baidu Map Android SDK — Map | 9.0.4 | Beijing Baidu Netcom Science and Technology Co., Ltd.; Baidu Maps Open Platform terms |
| Baidu Map Android SDK — Search | 9.0.4 | Beijing Baidu Netcom Science and Technology Co., Ltd.; Baidu Maps Open Platform terms |
| Baidu Map Android SDK — Util | 9.0.4 | Beijing Baidu Netcom Science and Technology Co., Ltd.; Baidu Maps Open Platform terms |

The Baidu SDK is pulled from Maven Central at build time. Its AARs and native
libraries are not copied into this repository's source tree. Before publishing
an APK, the distributor is responsible for confirming that the current Baidu
Maps Platform terms and privacy requirements permit the intended distribution.

The Baidu SDK is initialized only after the user accepts the in-app User
Agreement (including its privacy terms) and supplies their own AK. The AK and the resulting map requests are
handled under Baidu's terms; see the Baidu Maps Platform at
<https://lbsyun.baidu.com/> for the current policies.

### Baidu SDK embedded data and attributions

The Baidu Map Android SDK ships code or map data that carries these
attribution strings. PinShift does not bundle these components separately;
they are part of the Baidu SDK dependency. Keep the attribution and comply
with the providers' current terms when distributing a build:

- **Project OSRM** — Copyright © 2017 Project OSRM contributors. Project OSRM
  is distributed under the BSD 2-Clause License:
  <https://project-osrm.org/> · <https://opensource.org/license/bsd-2-clause>
- **OpenStreetMap** — map data © OpenStreetMap contributors, available under
  the Open Database License (ODbL): <https://www.openstreetmap.org/copyright> ·
  <https://opendatacommons.org/licenses/odbl/>
- **HERE** — © 2019 HERE: <https://www.here.com/>
- **Mapbox** — <https://www.mapbox.com/about/maps/>

These names may be trademarks of their respective owners. Confirm the full
attribution requirements in the Baidu SDK and the providers' current terms
before publishing.

## Test-only components

JUnit 4 is used for unit tests and is not shipped in the application.

## License texts

- Apache License 2.0: <https://www.apache.org/licenses/LICENSE-2.0>
- GNU Affero General Public License v3.0: [LICENSE](../LICENSE)

This notice is informational and is not legal advice. Confirm current upstream
terms before distributing a build.
