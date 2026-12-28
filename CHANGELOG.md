# Changelog

All notable changes to ZeroSignal are documented in this file.

## [v1.1.0] - 2026-12-28

### Changed
- Bumped Android release version to `1.1` (`versionCode = 2`).
- Upgraded GitHub Actions Android CI/CD workflow to JDK 21 (`actions/setup-java@v5`) matching AGP 9.1.1 / Gradle 9.3.1 / Robolectric 4.16.1.
- Added automated Android SDK license acceptance, executable check for `gradlew`, and ephemeral CI `debug.keystore` generation when absent.
- Added `.nojekyll` and `master` branch support for GitHub Pages deployment at `https://tahashiburrahman.github.io/zerosignal/`.
- Website dynamically fetches the latest published GitHub Release APK and `SHA256SUMS.txt` (zero fake download links).

## [v1.0.0] - 2026-12-28

### Added
- Initial Android MVP: local onboarding, Android Keystore ECDSA P-256 identity, ECDH P-256 + HKDF-SHA256 + AES-256-GCM encryption, Room offline database, BLE advertising/scanning and GATT transport architecture, signed RBAC rooms, invitations (Accept/Decline/Cancel/Expiry), private & group messaging, settings, privacy controls, and shared v1 protocol specification.
