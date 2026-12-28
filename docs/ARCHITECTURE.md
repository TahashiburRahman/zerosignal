# ZeroSignal Architecture (First Iteration — Android MVP)

**Tagline:** `ZERO SIGNAL. ZERO INTERNET. DIRECT CONNECTION.`  
**Developer:** Tahashibur Rahman

## Overview

ZeroSignal is a local-first, zero-server offline communication platform designed for Android (implemented first) and Windows (C# / .NET / WinUI 3 roadmap).

### Implemented Android Layers

1. **Shared Protocol (`com.example.core.protocol`)**
   - Dedicated BLE GATT Service UUID (`7e50516a-0001-4a3b-9c2d-8f0e1a2b3c4d`) and RFCOMM SPP UUID (`7e50516a-0002-4a3b-9c2d-8f0e1a2b3c4d`).
   - Non-sensitive 10-byte BLE service data payload (`[version][capabilities][8-byte device hash prefix]`).
   - Canonical length-prefixed chunking and Moshi JSON `ProtocolEnvelope` serialization.
2. **Security (`com.example.core.security`)**
   - `CryptoIdentityManager`: ECDSA P-256 (`secp256r1`) identity stored inside **Android Keystore**, plus AES-256-GCM Keystore wrapping for local room keys.
   - `SessionCipher`: Standard ECDH P-256 + HKDF-SHA256 + AES-256-GCM end-to-end encryption.
3. **Offline Persistence (`com.example.data.local`)**
   - Room SQLite database (`zerosignal_offline.db`) storing profile, rooms, members, signed room event logs, invitations, direct & group messages, delivery states, blocked users, sync cursors, and settings.
4. **Bluetooth Transport (`com.example.core.bluetooth`)**
   - `BluetoothPermissionHelper`: Scoped runtime permissions for Android 10–11, Android 12+ (`BLUETOOTH_SCAN`, `BLUETOOTH_ADVERTISE`, `BLUETOOTH_CONNECT`), and Android 13+ (`POST_NOTIFICATIONS`).
   - `BleTransportManager`: Real `BluetoothLeAdvertiser`, `BluetoothLeScanner`, `BluetoothGattServer`, and `BluetoothGatt` client with MTU negotiation, frame reassembly, and replay/duplicate suppression.
   - **Zero fake users or simulated ACKs.** Messages transition to `DELIVERED` strictly after receiving a signed `ACK` envelope from the recipient device.
5. **UI & MVVM (`com.example.ui`)**
   - Jetpack Compose + Material 3 with deep obsidian/charcoal dark theme, electric cyan accents, signal-green live indicators, and Light/System theme options.
   - Local bundled fonts: **Space Grotesk**, **Inter**, and **JetBrains Mono**.
   - Adaptive `NavigationBar` (compact) and `NavigationRail` (medium/expanded).

## Honest Scope & Limitations

- **Verified by unit tests & compilation in this environment:** protocol framing, ECDSA P-256 signing/verification, ECDH + HKDF + AES-256-GCM encryption, and full APK compilation.
- **Requires two physical Bluetooth LE devices for radio testing:** BLE advertising/scanning discovery, multi-peer GATT message delivery, invitation exchange, and reconnection sync.
- **Roadmap (not yet implemented):** Bluetooth Classic RFCOMM fallback implementation, multi-hop mesh routing, Wi-Fi Direct large file transfers, SQLCipher full-DB encryption, and native Windows WinUI 3 client.
