# ZeroSignal Architecture (v1.3 — Offline Mesh Edition)

**Tagline:** `ZERO SIGNAL. ZERO INTERNET. DIRECT CONNECTION.`  
**Developer:** Tahashibur Rahman

## Overview

ZeroSignal is a local-first, zero-server offline mesh communication platform designed for Android (implemented) and Windows (C# / .NET / WinUI 3 roadmap). Version 1.3 adds Bitchat/Bridgefy-inspired multi-hop BLE mesh networking, real ECDH room key distribution, and field-resilience controls.

### Implemented Android Layers

1. **Shared Protocol (`com.example.core.protocol`)**
   - Dedicated BLE GATT Service UUID (`7e50516a-0001-4a3b-9c2d-8f0e1a2b3c4d`) and RFCOMM SPP UUID (`7e50516a-0002-4a3b-9c2d-8f0e1a2b3c4d`).
   - Non-sensitive 10-byte BLE service data payload (`[version][capabilities][8-byte device hash prefix]`), now including `CAP_MESH_RELAY (0x10)`.
   - Multi-hop routing metadata (`ttl`, `hopCount`) **excluded** from canonical signature bytes so relays decrement TTL and increment hop counts without invalidating end-to-end ECDSA signatures.
   - New envelope types: `ROOM_KEY_GRANT` and `MESH_BROADCAST`.
2. **Security (`com.example.core.security`)**
   - `CryptoIdentityManager`: ECDSA P-256 (`secp256r1`) identity stored inside **Android Keystore**, plus AES-256-GCM Keystore wrapping for local room keys.
   - `SessionCipher`: Standard ECDH P-256 + HKDF-SHA256 + AES-256-GCM encryption for direct chats (`ZeroSignal-v1-Direct`) and room key wrapping (`ZeroSignal-v1-RoomKeyGrant`).
3. **Offline Persistence (`com.example.data.local`)**
   - Room SQLite database **version 2** (`zerosignal_offline.db`, lossless `MIGRATION_1_2`) storing profile, rooms, members, signed room event logs, invitations, direct & group messages, delivery states, blocked users, sync cursors, settings (`meshRelayEnabled`, `backgroundMeshService`), `mesh_broadcasts`, and `mesh_packets` (6-hour store-and-forward buffer capped at 150 packets).
4. **Bluetooth Transport (`com.example.core.bluetooth`)**
   - `BleTransportManager`: Real `BluetoothLeAdvertiser`, `BluetoothLeScanner`, `BluetoothGattServer`, and `BluetoothGatt` client with dual `deviceId`/rotating-RPA address indexing, 15s-cooldown two-way `HELLO` echo, 1200ms MTU fallback to `discoverServices()`, `TX_POWER_HIGH`, self-loop suppression, and `broadcastEnvelope()` flooding.
   - `MeshForegroundService`: Optional `connectedDevice` foreground service with persistent notification and Stop action for screen-off mesh relaying.
   - **Zero fake users or simulated ACKs.**
5. **UI & MVVM (`com.example.ui`)**
   - Jetpack Compose + Material 3 with adaptive `NavigationBar`/`NavigationRail` and local bundled fonts (Space Grotesk, Inter, JetBrains Mono).
   - Dedicated `MeshBroadcastScreen` for `#nearby`, `#alert`, and `#help` signed public local broadcasts with explicit unencrypted warning, hop count, and TTL indicators.
   - Emergency Panic Wipe with confirmation dialog in Privacy & Security.
   - Adaptive launcher icon with dedicated Android 13+ vector monochrome layer (`ic_launcher_monochrome.xml`).

## Honest Scope & Limitations

- **Verified by unit tests & compilation in this environment:** protocol framing, `CAP_MESH_RELAY` beacon flags, multi-hop `nextHopCopy()` signature preservation & TTL cutoff, ECDSA P-256 signing/verification, ECDH + HKDF + AES-256-GCM direct & `ROOM_KEY_GRANT` key wrapping, and full APK compilation.
- **Requires 2–3 physical Bluetooth LE devices for radio testing:** real-world BLE range, multi-hop relay throughput, OEM background persistence, and `ROOM_KEY_GRANT` radio exchange.
- **Roadmap (not yet implemented):** Bluetooth Classic RFCOMM fallback implementation, Wi-Fi Direct large file transfers, SQLCipher full-DB encryption, and native Windows WinUI 3 client.
