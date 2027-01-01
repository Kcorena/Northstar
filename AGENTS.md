# Northstar map edition

[Build from source](README.en.md#build-from-source) · [Release notes](docs/releases) · [Publishing script](scripts/release.ps1)

Keep this repository scoped to the Android map, route library, virtual location service and floating joystick. Do not import unrelated projects, captures, private backups, credentials or signing material.

Maintain one position state. The outer ring changes bearing and the center toggles movement. Pausing holds the simulated location. Only an explicit stop ends the simulation.

## Release policy

The owner requests a GitHub release for each completed update to this edition. For changes made on the maintainer's machine, unless the owner asks to keep them local:

1. Bump versionCode and versionName in android-app/build.gradle.kts. Keep the HTTP user agent version current. Update both README files and write bilingual notes in docs/releases/vX.Y.Z.md.
2. Check the diff for personal data and unrelated files. Commit reviewed changes on main. Keep the public signing key outside the checkout.
3. With JDK 21, ANDROID_HOME and GitHub CLI configured, run `pwsh -File scripts/release.ps1 -Publish`. The script tests, builds, signs locally, pushes main, verifies draft asset hashes and publishes to Kcorena/Northstar. Without -Publish it only creates local artifacts.
4. Verify the public tag, commit and APK. If publishing fails, preserve the original tag and report the blocker. Do not replace an existing version or silently change signing keys.

Do not install or change anything on a phone unless the owner asks for that step.
