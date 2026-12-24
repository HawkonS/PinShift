# Contributing

Thank you for considering a contribution to PinShift. Issues and focused pull requests are welcome.

## Development

You need Git, JDK 17, Android SDK Platform 35 and Build Tools 35. Open the project in Android Studio or point `ANDROID_HOME` / `local.properties` at your SDK. Do not commit `local.properties`.

Run unit tests, lint and a debug build from the repository root before opening a pull request:

```bash
./gradlew --no-daemon --no-configuration-cache :core:test :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleRelease
```

Device checks are manual because mock-location and overlay grants live in system settings. Before requesting review of behaviour changes, verify on a physical or emulated Android 8.0+ device:

- consent, onboarding and coordinate-mode startup without a network or map key;
- precise-location, overlay and notification permission flows;
- selecting 移点 as the mock-location app, starting and stopping a simulation, and the notification stop action;
- mock test-provider cleanup after stopping (GPS, NETWORK and, on Android 12+, FUSED no longer show `[mock]`);
- the floating handle, expanding/collapsing, joystick movement, rotation and history selection;
- history retention/clear actions and the settings dialogs.

## Issues

Before opening an issue, check whether it has already been reported. Include the app version, Android version and device, steps to reproduce, and the expected and actual results. Remove credentials, personal information, locations and unrelated log data before sharing logs. For security issues, use GitHub's private vulnerability reporting feature when available instead of posting exploit details publicly.

## Pull requests

- Keep each pull request focused on one problem or improvement and target the `main` branch.
- Explain the problem and the change, link a related issue when there is one, and fill in the pull request template when present.
- Add or update tests when behaviour changes. Include a screenshot for user-visible interface changes.
- Update user-facing documentation when behaviour or configuration changes.
- Do not include map credentials, signing keys, passwords, `local.properties`, generated APKs, logs, or other private runtime data.
- Identify new dependencies and third-party code clearly, and make sure their licenses and distribution terms are compatible with AGPL-3.0-only and the project's distribution model. Do not copy code or assets from projects whose license terms are incompatible.
- Run the checks listed under Development and report any that you could not run.

## Commit messages

Use [Conventional Commits](https://www.conventionalcommits.org/) for every commit message and pull request title:

```text
type(scope): summary
```

- **English is required** for the entire title, including the scope and summary.
- **A scope is required**. Start it with a lowercase English letter and use only lowercase English letters, digits, and hyphens.
- **The entire commit message must be a single title line**. Do not add a body, footers, trailers, or a second `-m` argument.
- **The complete title must be 72 characters or fewer**, including the type, scope, spaces, and punctuation.
- Keep the type and scope lowercase. Start the summary with a lowercase imperative verb, such as `add`, `fix`, `remove`, `update`, or `document`.
- Proper names and technical identifiers in the summary may retain their original capitalization, such as `Android`, `GitHub`, `SDK`, and `JAVA_HOME`.
- Do not end the title with a period or whitespace, and do not use emoji.
- Keep each commit focused on one logical change. Describe the actual change; avoid vague summaries such as `update code` or `fix bug`.
- For an incompatible change, put `!` after the scope and before the colon: `type(scope)!: summary`.
- Put context, issue references, validation details, and migration notes in the pull request description.

Use one of these types:

| Type | Use for |
| --- | --- |
| `feat` | New user-visible functionality |
| `fix` | Bug, regression, or compatibility fixes |
| `refactor` | Code restructuring without behavior changes |
| `ui` | Visual styling or interaction adjustments |
| `perf` | Performance improvements |
| `docs` | Documentation changes |
| `test` | Test additions or updates |
| `build` | Build configuration, dependencies, tooling, or packaging |
| `ci` | CI workflows and automation |
| `chore` | Maintenance that fits no other type |
| `revert` | Reverting an earlier change |

Preferred scopes:

| Scope | Area |
| --- | --- |
| `app` | Application behaviour, UI, location services, and history |
| `android` | Android compatibility, manifest, and SDK integration |
| `map` | Map plugins, search, reverse geocoding and credentials |
| `overlay` | Floating control panel and joystick |
| `ui` | Visual styling or interaction adjustments |
| `core` | Pure Kotlin models, math and policies |
| `build` | Build configuration, dependencies, tooling, or packaging |
| `ci` | CI workflows and automation |
| `docs` | README files and project documentation |
| `repo` | Repository-level configuration and contribution guidelines |

Examples:

```text
feat(app): add manual coordinate entry
fix(android): handle test provider cleanup after stop
test(core): cover coordinate parsing edge cases
docs(repo): document open-source contribution workflow
feat(map)!: change the map plugin entry point
```

## License

PinShift is distributed under the GNU Affero General Public License v3.0 only. By submitting a contribution, you confirm that you have the right to contribute it and agree that it may be distributed under the same license. See [LICENSE](./LICENSE) and retain existing copyright, attribution, and license notices.
