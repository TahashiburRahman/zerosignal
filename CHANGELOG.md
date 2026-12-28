# Changelog

All notable changes to ZeroSignal are documented in this file.

## [v1.3.2] - 2026-12-28

### Fixed
- **Adaptive Launcher Icon Background:** Replaced invalid `<resources><color>` XML inside `res/drawable/ic_launcher_background.xml` with a proper 108dp `<vector>` solid `#070E14` drawable matching the exact corner pixel of the ZeroSignal emblem, and enlarged foreground layer to 72dp inside the safe zone so the APK icon renders sharply on all Android launchers.

### Added
- **README Banner (`website/assets/banner.png`):** Custom 1280×640 hero banner featuring the ZeroSignal APK icon, mesh/radar artwork, and Space Grotesk / JetBrains Mono / Inter typography.
- **Social Share Preview (`website/assets/og-share.png` & `icon-512.png`):** Added 1200×630 Open Graph and Twitter Card metadata (`og:image`, `twitter:image`, `theme-color`, `apple-touch-icon`) so shared links on WhatsApp, Telegram, Discord, Facebook, and X display the ZeroSignal logo and banner.

## [v1.3.1] - 2026-12-28

### Fixed
- **BLE Advertising Code 1 (`ADVERTISE_FAILED_DATA_TOO_LARGE`):** Split the 128-bit Service UUID into the primary `advertiseData` packet (21 bytes) and the 10-byte protocol beacon into `scanResponseData` (28 bytes) to fit strictly inside the 31-byte legacy BLE advertising limit (previously 49 bytes combined). Added human-readable error messages, `ALREADY_STARTED` handling, and a UUID-only fallback retry.
- **Website Download Fallback:** Pointed static HTML download links to `/releases/latest` instead of hardcoding a specific tag URL so the site never returns 404 before a new release finishes building.
- **CI Release Tag Handling:** Updated `.github/workflows/android-build-release.yml` to resolve `tag_name` cleanly from `github.event.release.tag_name` or tag pushes.

## [v1.3.0] - 2026-12-28

### Added
- **Multi-Hop BLE Mesh Relay (Bitchat / Bridgefy style):** Added `ttl` and `hopCount` routing metadata excluded from canonical ECDSA signing bytes so relay nodes decrement TTL (default `5`, max `7`) and forward opaque packets without breaking E2E authenticity.
- **Store-and-Forward Buffer:** Added persistent `mesh_packets` Room table (6-hour expiry, 150-packet cap) that automatically flushes queued envelopes when new peers complete handshake.
- **Public Local Mesh Broadcasts (`#nearby`, `#alert`, `#help`):** New `MeshBroadcastScreen` with channel filters, verified ECDSA badges, hop/TTL indicators, 280-char composer, and explicit unencrypted public broadcast warning banner.
- **Real `ROOM_KEY_GRANT` Exchange:** Inviter now encrypts the real 256-bit room key via ECDH P-256 (`ZeroSignal-v1-RoomKeyGrant`) upon accepted `INVITE_RESPONSE`; invitee verifies admin sender before unwrapping and sealing into Android Keystore.
- **Screen-Off Mesh Service:** Optional `MeshForegroundService` (`foregroundServiceType="connectedDevice"`) with persistent notification and Stop action.
- **Emergency Panic Wipe:** One-tap confirmed action in Privacy & Security that immediately halts BLE/foreground service and erases local rooms, chats, broadcasts, mesh buffer, and block lists.
- **Adaptive Monochrome Launcher Icon & Web Favicon:** Added `ic_launcher_monochrome.xml` for Android 13+ themed icons and generated `website/assets/icon.png` for the GitHub Pages site.

### Fixed
- **Dual RPA / `deviceId` Link Indexing:** Resolved real-device GATT client/server mismatch caused by rotating Bluetooth Random Private Addresses.
- **Two-Way `HELLO` Echo:** GATT server now echoes own signed `HELLO` (15s per-address cooldown) so both phones learn each other's verified identity and ECDH key.
- **OEM MTU Negotiation Stall:** Added 1200ms fallback to `discoverServices()` when Android vendor stacks stall `requestMtu(512)`.
- **Self-Loop Suppression & Peer Deduplication:** Ignored self-originated envelopes and deduplicated emitted nearby peers by `deviceId`.
- **Database Migration:** Upgraded Room schema to `version = 2` with lossless `MIGRATION_1_2`.

### Changed
- Bumped Android version to `1.3` (`versionCode = 3`).
- Updated website (`website/index.html`), architecture docs, shared protocol spec (`zerosignal_protocol_v1.json`), and About screen to reflect v1.3 capabilities and honest physical-hardware verification status.
- Added `release: [published]` trigger to `.github/workflows/android-build-release.yml`.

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
