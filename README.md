<div align="center">
  <img src="website/assets/icon.png" alt="ZeroSignal Icon" width="96" height="96" />
  <h1>ZeroSignal</h1>
  <p><strong>ZERO SIGNAL. ZERO INTERNET. DIRECT CONNECTION.</strong></p>
  <p>
    Offline, zero-server, multi-hop Bluetooth LE encrypted messaging for Android.
    <br />
    No internet · No SIM card · No cloud accounts · No central servers.
  </p>

  <p>
    <a href="https://github.com/TahashiburRahman/zerosignal/releases/download/v1.3.1/ZeroSignal-Android-v1.3.1.apk"><strong>⬇ Download ZeroSignal v1.3.1 APK</strong></a>
    ·
    <a href="https://github.com/TahashiburRahman/zerosignal/releases/download/v1.3.1/SHA256SUMS.txt">SHA256SUMS.txt</a>
    ·
    <a href="https://github.com/TahashiburRahman/zerosignal/releases/latest">Latest Release</a>
    ·
    <a href="https://tahashiburrahman.github.io/zerosignal/">Website</a>
  </p>
</div>

---

## Download & Install (Android)

| File | Link |
| --- | --- |
| **Android APK (v1.3.1)** | [ZeroSignal-Android-v1.3.1.apk](https://github.com/TahashiburRahman/zerosignal/releases/download/v1.3.1/ZeroSignal-Android-v1.3.1.apk) |
| **SHA-256 Checksum** | [SHA256SUMS.txt](https://github.com/TahashiburRahman/zerosignal/releases/download/v1.3.1/SHA256SUMS.txt) |
| **Always Latest** | [GitHub Releases (Latest)](https://github.com/TahashiburRahman/zerosignal/releases/latest) |

> **Note:** Direct `v1.3.1` download links become active once you publish the **`v1.3.1`** GitHub Release and the **Android Build & Release** workflow finishes building and uploading the APK.

### Verify & Sideload
1. Download `ZeroSignal-Android-v1.3.1.apk` and `SHA256SUMS.txt`.
2. Verify integrity:
   ```bash
   sha256sum -c SHA256SUMS.txt
   ```
3. On your Android device (Android 7.0 / API 24+), enable **Install unknown apps** and install the APK.
4. Grant **Nearby devices / Bluetooth** permissions and turn on Bluetooth. **No system Bluetooth pairing is required**—ZeroSignal discovers compatible devices directly inside the app over BLE.

---

## What’s New in v1.3.1

- **Fixed BLE Advertising Code 1 (`ADVERTISE_FAILED_DATA_TOO_LARGE`):** Split the 128-bit Service UUID into the primary `advertiseData` packet (21 bytes) and the 10-byte protocol beacon into `scanResponseData` (28 bytes), staying safely within Android’s **31-byte** legacy BLE limit. Added passive-scan fallback, `ALREADY_STARTED` handling, and human-readable error codes.
- **Multi-Hop BLE Mesh Relay (Bitchat / Bridgefy style):** Opt-in packet relaying forwards opaque signed and encrypted envelopes up to **5 hops** (max 7) with a **6-hour / 150-packet** store-and-forward buffer.
- **Public Local Mesh Channels (`#nearby`, `#alert`, `#help`):** Signed local broadcast channels showing hop counts and TTL, with an explicit warning that public broadcasts are **unencrypted**.
- **Real `ROOM_KEY_GRANT` Exchange:** When an invited member accepts a room invite, the room admin wraps the real 256-bit room key using ECDH P-256 so the invitee can decrypt real room messages.
- **Real-Device BLE Transport Hardening:** Dual rotating-RPA / `deviceId` tracking, two-way signed `HELLO` echo (15s cooldown), 1200ms MTU negotiation fallback, and self-loop suppression.
- **Screen-Off Mesh Service & Emergency Panic Wipe:** Optional `connectedDevice` foreground service with persistent notification and Stop action, plus a confirmed one-tap wipe that stops radio/service and erases local data.
- **Adaptive Monochrome Icon & Website:** Added Android 13+ themed monochrome vector launcher icon and updated the GitHub Pages site to use the app icon and resilient `/releases/latest` fallback links.

---

## Security & Cryptography

- **Device Identity:** ECDSA P-256 (`secp256r1`, `SHA256withECDSA`) generated inside **Android Keystore**. No phone number, email, or password.
- **End-to-End Encryption:** Direct messages and `ROOM_KEY_GRANT` key wrapping use **ECDH P-256 + HKDF-SHA256 + AES-256-GCM**.
- **Signature Preservation Across Relays:** Canonical signing bytes (`ZS1|...`) deliberately exclude mutable `ttl` and `hopCount` fields so intermediate relay nodes never break end-to-end signatures.
- **Beacon Privacy:** BLE advertisements never leak usernames, room names, or private keys—only a 10-byte beacon (`version`, `capabilities` flags including `CAP_MESH_RELAY`, and an 8-byte hash prefix).
- **Local Storage:** All profiles, rooms, events, invitations, messages, broadcasts, and the store-and-forward buffer live locally in **Room SQLite v2** (`zerosignal_offline.db`).

> **Public Broadcast Notice:** `#nearby`, `#alert`, and `#help` are intentionally readable by anyone in mesh range for fast emergency coordination (ECDSA-signed to prevent spoofing). Use **Rooms** or **Direct Chats** for end-to-end encrypted messaging.

---

## Honest Verification Status

- ✅ **Verified in CI & container:** Kotlin/Compose APK compilation, protocol framing, legacy 31-byte BLE packet budget, `CAP_MESH_RELAY` flag, multi-hop `nextHopCopy()` signature preservation & TTL cutoff, ECDSA tamper rejection, and ECDH `ROOM_KEY_GRANT` round-trip.
- ⏳ **Requires 2–3 physical Android phones:** Real-world BLE discovery range, multi-hop relay throughput, OEM background persistence, and live `ROOM_KEY_GRANT` exchange.
- 🗺️ **Roadmap:** Bluetooth Classic RFCOMM fallback, Wi-Fi Direct large file transfers, SQLCipher full-DB encryption, and native Windows (C# / .NET / WinUI 3) client.

---

## Build & Test Locally

Requires **JDK 21** (matching AGP 9.1.1 / Gradle 9.3.1 / Robolectric 4.16.1).

```bash
chmod +x gradlew
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug
```

Debug APK output: `app/build/outputs/apk/debug/app-debug.apk`.

---

## Project Structure

- `app/` — Android Jetpack Compose app (`core/bluetooth`, `core/protocol`, `core/security`, `data/local`, `data/repository`, `ui/`)
- `shared/protocol/zerosignal_protocol_v1.json` — Cross-platform ZeroSignal v1.3 wire protocol spec
- `docs/ARCHITECTURE.md` — Architecture and security overview
- `website/` — GitHub Pages landing page (`https://tahashiburrahman.github.io/zerosignal/`)
- `.github/workflows/` — Automated Android build/release APK + SHA-256 checksums and GitHub Pages deployment
- `CHANGELOG.md` — Release history

---

**Developer:** Tahashibur Rahman
