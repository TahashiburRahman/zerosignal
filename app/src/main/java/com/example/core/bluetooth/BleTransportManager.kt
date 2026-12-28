package com.example.core.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothGattServer
import android.bluetooth.BluetoothGattServerCallback
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.bluetooth.le.BluetoothLeAdvertiser
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.ParcelUuid
import android.util.Log
import com.example.core.protocol.HelloPayload
import com.example.core.protocol.ProtocolEnvelope
import com.example.core.protocol.ZeroSignalProtocol
import com.example.data.model.AdvertisingState
import com.example.data.model.BluetoothRadioState
import com.example.data.model.DiscoveryState
import com.example.data.model.NearbyPeer
import com.example.data.model.PeerConnectionState
import com.example.data.model.TransportStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * Real offline Bluetooth Low Energy discovery, advertising, and multi-hop framed GATT transport.
 *
 * v1.3 Reverse-Engineered Real-Device Fixes:
 * - Resolves links by BOTH `deviceId` AND rotating BLE RPA `bluetoothAddress`.
 * - Echoes a signed `HELLO` reply on incoming handshakes (with cooldown) so both devices always
 *   learn each other's verified username, ECDSA pubkey, and ECDH key.
 * - Guards `requestMtu()` with a 1200ms fallback calling `discoverServices()` on OEM stacks
 *   that swallow the MTU callback.
 * - Supports `broadcastEnvelope()` for genuine multi-hop mesh flooding & store-and-forward replay.
 * - Zero fake peers. Zero simulated connections. Zero fabricated delivery ACKs.
 */
class BleTransportManager(
    private val context: Context,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val envelopeAdapter = ZeroSignalProtocol.moshi.adapter(ProtocolEnvelope::class.java)
    private val helloAdapter = ZeroSignalProtocol.moshi.adapter(HelloPayload::class.java)

    private val _transportStatus = MutableStateFlow(TransportStatus())
    val transportStatus: StateFlow<TransportStatus> = _transportStatus.asStateFlow()

    private val _nearbyPeers = MutableStateFlow<List<NearbyPeer>>(emptyList())
    val nearbyPeers: StateFlow<List<NearbyPeer>> = _nearbyPeers.asStateFlow()

    private val _incomingEnvelopes = MutableSharedFlow<IncomingFrame>(extraBufferCapacity = 128)
    val incomingEnvelopes: SharedFlow<IncomingFrame> = _incomingEnvelopes.asSharedFlow()

    private val _newPeerHandshaked = MutableSharedFlow<String>(extraBufferCapacity = 32)
    val newPeerHandshaked: SharedFlow<String> = _newPeerHandshaked.asSharedFlow()

    // Active peer caches indexed by both deviceId & RPA bluetoothAddress
    private val peersByAddress = ConcurrentHashMap<String, NearbyPeer>()
    private val addressByDeviceId = ConcurrentHashMap<String, String>()
    private val deviceIdByAddress = ConcurrentHashMap<String, String>()
    private val clientGatts = ConcurrentHashMap<String, BluetoothGatt>()
    private val txCharacteristics = ConcurrentHashMap<String, BluetoothGattCharacteristic>()
    private val negotiatingMtus = ConcurrentHashMap<String, Int>()
    private val mtuFallbackJobs = ConcurrentHashMap<String, Job>()
    private val serverSubscribedDevices = ConcurrentHashMap<String, BluetoothDevice>()
    private val lastHelloReplyMs = ConcurrentHashMap<String, Long>()

    // Per-sender frame reassembly buffers & replay deduplication
    private val reassemblyBuffers = ConcurrentHashMap<String, FrameReassembler>()
    private val seenEventIds = LinkedHashMap<String, Long>(512, 0.75f, true)
    private val relayedCounter = AtomicInteger(0)
    private val sendMutex = Mutex()

    private var scanner: BluetoothLeScanner? = null
    private var advertiser: BluetoothLeAdvertiser? = null
    private var gattServer: BluetoothGattServer? = null
    private var pruneJob: Job? = null
    private var receiverRegistered = false
    private var helloEnvelopeProvider: (() -> ProtocolEnvelope?)? = null
    private var localDeviceId: String = ""
    private var localCapabilities: Byte =
        (ZeroSignalProtocol.CAP_BLE_GATT.toInt() or
            ZeroSignalProtocol.CAP_DIRECT_CHAT.toInt() or
            ZeroSignalProtocol.CAP_MESH_RELAY.toInt()).toByte()

    private val bluetoothStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            if (intent?.action == BluetoothAdapter.ACTION_STATE_CHANGED) {
                refreshRadioState()
                val state = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)
                if (state == BluetoothAdapter.STATE_OFF || state == BluetoothAdapter.STATE_TURNING_OFF) {
                    stopAll()
                }
            }
        }
    }

    data class IncomingFrame(
        val envelope: ProtocolEnvelope,
        val fromAddress: String,
    )

    fun configureIdentity(
        deviceId: String,
        advertisePublicRooms: Boolean,
        meshRelayEnabled: Boolean,
        helloProvider: () -> ProtocolEnvelope?,
    ) {
        localDeviceId = deviceId
        helloEnvelopeProvider = helloProvider
        var caps = ZeroSignalProtocol.CAP_BLE_GATT.toInt() or ZeroSignalProtocol.CAP_DIRECT_CHAT.toInt()
        if (advertisePublicRooms) caps = caps or ZeroSignalProtocol.CAP_PUBLIC_ROOMS.toInt()
        if (meshRelayEnabled) caps = caps or ZeroSignalProtocol.CAP_MESH_RELAY.toInt()
        localCapabilities = caps.toByte()
        if (!receiverRegistered) {
            try {
                context.registerReceiver(
                    bluetoothStateReceiver,
                    IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED),
                )
                receiverRegistered = true
            } catch (_: Exception) {
            }
        }
        refreshRadioState()
    }

    fun setForegroundServiceRunning(running: Boolean) {
        _transportStatus.update { it.copy(foregroundServiceRunning = running) }
    }

    fun recordRelayedPacket() {
        val count = relayedCounter.incrementAndGet()
        _transportStatus.update { it.copy(relayedPacketCount = count) }
    }

    fun refreshRadioState(): BluetoothRadioState {
        val state = BluetoothPermissionHelper.evaluateRadioState(context)
        val detail = when (state) {
            BluetoothRadioState.READY -> when {
                _transportStatus.value.foregroundServiceRunning ->
                    "Mesh service active (screen-off capable)"
                _transportStatus.value.discoveryState == DiscoveryState.SCANNING ->
                    "Scanning for nearby ZeroSignal mesh nodes"
                _transportStatus.value.advertisingState == AdvertisingState.ADVERTISING ->
                    "Visible to nearby ZeroSignal mesh nodes"
                else -> "Bluetooth LE ready"
            }
            BluetoothRadioState.OFF -> "Bluetooth is turned off"
            BluetoothRadioState.PERMISSION_REQUIRED -> "Bluetooth permissions required"
            BluetoothRadioState.UNSUPPORTED -> "No Bluetooth LE hardware on this device"
        }
        _transportStatus.update {
            it.copy(
                radioState = state,
                statusDetail = detail,
                connectedPeerCount = activeUniquePeerCount(),
            )
        }
        return state
    }

    @SuppressLint("MissingPermission")
    fun startDiscoveryAndGatt(discoverable: Boolean) {
        val radioState = refreshRadioState()
        if (radioState != BluetoothRadioState.READY) {
            _transportStatus.update {
                it.copy(
                    discoveryState = DiscoveryState.IDLE,
                    advertisingState = AdvertisingState.IDLE,
                    lastError = when (radioState) {
                        BluetoothRadioState.UNSUPPORTED -> "Bluetooth LE hardware unavailable"
                        BluetoothRadioState.OFF -> "Turn on Bluetooth to discover nearby users"
                        BluetoothRadioState.PERMISSION_REQUIRED -> "Grant Bluetooth permissions to begin discovery"
                        BluetoothRadioState.READY -> null
                    },
                )
            }
            return
        }

        startGattServer()
        startScanning()
        if (discoverable) {
            startAdvertising()
        } else {
            stopAdvertising()
        }
        startPruneLoop()
    }

    @SuppressLint("MissingPermission")
    fun startScanning() {
        if (!BluetoothPermissionHelper.hasScanPermission(context)) {
            refreshRadioState()
            return
        }
        val adapter = bluetoothManager?.adapter ?: run {
            refreshRadioState()
            return
        }
        if (!adapter.isEnabled) {
            refreshRadioState()
            return
        }
        scanner = adapter.bluetoothLeScanner
        val leScanner = scanner ?: run {
            _transportStatus.update {
                it.copy(discoveryState = DiscoveryState.ERROR, lastError = "BLE scanner unavailable")
            }
            return
        }

        try {
            leScanner.stopScan(scanCallback)
        } catch (_: Exception) {
        }

        val filter = ScanFilter.Builder()
            .setServiceUuid(ParcelUuid(ZeroSignalProtocol.SERVICE_UUID))
            .build()
        val settings = ScanSettings.Builder()
            .setScanMode(
                if (_transportStatus.value.foregroundServiceRunning)
                    ScanSettings.SCAN_MODE_BALANCED
                else
                    ScanSettings.SCAN_MODE_LOW_LATENCY,
            )
            .build()

        try {
            leScanner.startScan(listOf(filter), settings, scanCallback)
            _transportStatus.update {
                it.copy(
                    discoveryState = DiscoveryState.SCANNING,
                    statusDetail = "Scanning for nearby ZeroSignal mesh nodes",
                    lastError = null,
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start BLE scan", e)
            _transportStatus.update {
                it.copy(
                    discoveryState = DiscoveryState.ERROR,
                    lastError = e.message ?: "Unable to start BLE scan",
                )
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun stopScanning() {
        if (BluetoothPermissionHelper.hasScanPermission(context)) {
            try {
                scanner?.stopScan(scanCallback)
            } catch (_: Exception) {
            }
        }
        _transportStatus.update { it.copy(discoveryState = DiscoveryState.IDLE) }
        refreshRadioState()
    }

    @SuppressLint("MissingPermission")
    fun startAdvertising() {
        if (!BluetoothPermissionHelper.hasAdvertisePermission(context)) {
            refreshRadioState()
            return
        }
        val adapter = bluetoothManager?.adapter ?: return
        if (!adapter.isEnabled) return
        if (!adapter.isMultipleAdvertisementSupported) {
            _transportStatus.update {
                it.copy(
                    advertisingState = AdvertisingState.UNSUPPORTED,
                    lastError = "Device does not support BLE peripheral advertising",
                )
            }
            return
        }

        advertiser = adapter.bluetoothLeAdvertiser
        val leAdv = advertiser ?: run {
            _transportStatus.update { it.copy(advertisingState = AdvertisingState.UNSUPPORTED) }
            return
        }

        try {
            leAdv.stopAdvertising(advertiseCallback)
        } catch (_: Exception) {
        }

        val settings = AdvertiseSettings.Builder()
            .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_LATENCY)
            .setConnectable(true)
            .setTimeout(0)
            .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_HIGH)
            .build()

        // Legacy BLE limit is 31 bytes per packet:
        // - Primary advertiseData: Flags (3B) + 128-bit Service UUID (18B) = 21 bytes (<= 31B)
        // - Scan response packet: 128-bit Service Data (2B header + 16B UUID + 10B beacon) = 28 bytes (<= 31B)
        val serviceUuid = ParcelUuid(ZeroSignalProtocol.SERVICE_UUID)
        val serviceData = ZeroSignalProtocol.encodeServiceData(localDeviceId, localCapabilities)
        val advertiseData = AdvertiseData.Builder()
            .setIncludeDeviceName(false)
            .setIncludeTxPowerLevel(false)
            .addServiceUuid(serviceUuid)
            .build()
        val scanResponseData = AdvertiseData.Builder()
            .setIncludeDeviceName(false)
            .setIncludeTxPowerLevel(false)
            .addServiceData(serviceUuid, serviceData)
            .build()

        usedAdvertiseFallback = false
        try {
            leAdv.startAdvertising(settings, advertiseData, scanResponseData, advertiseCallback)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start BLE advertising", e)
            _transportStatus.update {
                it.copy(
                    advertisingState = AdvertisingState.ERROR,
                    lastError = e.message ?: "Unable to start BLE advertising",
                )
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun startUuidOnlyFallbackAdvertising() {
        if (!BluetoothPermissionHelper.hasAdvertisePermission(context)) return
        val leAdv = advertiser ?: return
        val settings = AdvertiseSettings.Builder()
            .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_LATENCY)
            .setConnectable(true)
            .setTimeout(0)
            .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_HIGH)
            .build()
        val advertiseData = AdvertiseData.Builder()
            .setIncludeDeviceName(false)
            .setIncludeTxPowerLevel(false)
            .addServiceUuid(ParcelUuid(ZeroSignalProtocol.SERVICE_UUID))
            .build()
        try {
            leAdv.startAdvertising(settings, advertiseData, advertiseCallback)
        } catch (e: Exception) {
            Log.e(TAG, "UUID-only fallback BLE advertising failed", e)
        }
    }

    private var usedAdvertiseFallback = false

    @SuppressLint("MissingPermission")
    fun stopAdvertising() {
        if (BluetoothPermissionHelper.hasAdvertisePermission(context)) {
            try {
                advertiser?.stopAdvertising(advertiseCallback)
            } catch (_: Exception) {
            }
        }
        _transportStatus.update { it.copy(advertisingState = AdvertisingState.IDLE) }
    }

    @SuppressLint("MissingPermission")
    private fun startGattServer() {
        if (!BluetoothPermissionHelper.hasConnectPermission(context)) return
        if (gattServer != null) return
        val server = try {
            bluetoothManager?.openGattServer(context, gattServerCallback)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to open GATT server", e)
            null
        } ?: return

        val service = BluetoothGattService(
            ZeroSignalProtocol.SERVICE_UUID,
            BluetoothGattService.SERVICE_TYPE_PRIMARY,
        )

        val identityChar = BluetoothGattCharacteristic(
            ZeroSignalProtocol.CHAR_IDENTITY_UUID,
            BluetoothGattCharacteristic.PROPERTY_READ,
            BluetoothGattCharacteristic.PERMISSION_READ,
        )

        val rxChar = BluetoothGattCharacteristic(
            ZeroSignalProtocol.CHAR_RX_UUID,
            BluetoothGattCharacteristic.PROPERTY_WRITE or BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE,
            BluetoothGattCharacteristic.PERMISSION_WRITE,
        )

        val txChar = BluetoothGattCharacteristic(
            ZeroSignalProtocol.CHAR_TX_UUID,
            BluetoothGattCharacteristic.PROPERTY_NOTIFY or BluetoothGattCharacteristic.PROPERTY_READ,
            BluetoothGattCharacteristic.PERMISSION_READ,
        )
        val cccd = BluetoothGattDescriptor(
            ZeroSignalProtocol.CCCD_UUID,
            BluetoothGattDescriptor.PERMISSION_READ or BluetoothGattDescriptor.PERMISSION_WRITE,
        )
        txChar.addDescriptor(cccd)

        service.addCharacteristic(identityChar)
        service.addCharacteristic(rxChar)
        service.addCharacteristic(txChar)
        try {
            server.addService(service)
            gattServer = server
        } catch (e: Exception) {
            Log.e(TAG, "Failed to add GATT service", e)
        }
    }

    @SuppressLint("MissingPermission")
    fun connectToPeer(peer: NearbyPeer) {
        if (!BluetoothPermissionHelper.hasConnectPermission(context)) return
        val adapter = bluetoothManager?.adapter ?: return
        if (!adapter.isEnabled) return
        if (clientGatts.containsKey(peer.bluetoothAddress)) return

        val device = try {
            adapter.getRemoteDevice(peer.bluetoothAddress)
        } catch (_: Exception) {
            return
        }

        updatePeerState(peer.bluetoothAddress, PeerConnectionState.CONNECTING)
        try {
            val gatt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                device.connectGatt(context, false, gattClientCallback, BluetoothDevice.TRANSPORT_LE)
            } else {
                device.connectGatt(context, false, gattClientCallback)
            }
            if (gatt != null) {
                clientGatts[peer.bluetoothAddress] = gatt
            }
        } catch (e: Exception) {
            Log.e(TAG, "connectGatt failed for ${peer.bluetoothAddress}", e)
            updatePeerState(peer.bluetoothAddress, PeerConnectionState.DISCOVERED)
        }
    }

    /**
     * Sends a signed ProtocolEnvelope to a peer by deviceId across ANY active BLE link
     * (resolving Android rotating RPA addresses transparently).
     */
    @SuppressLint("MissingPermission")
    suspend fun sendEnvelope(targetDeviceId: String, envelope: ProtocolEnvelope): Boolean =
        sendMutex.withLock {
            if (!BluetoothPermissionHelper.hasConnectPermission(context)) return@withLock false
            val targetAddress = addressByDeviceId[targetDeviceId] ?: return@withLock false
            sendEnvelopeToAddressLocked(targetAddress, envelope)
        }

    /**
     * Broadcasts an envelope to all currently connected BLE peers (for multi-hop mesh relay
     * and `#nearby` public emergency broadcasts), optionally excluding the originating sender.
     */
    @SuppressLint("MissingPermission")
    suspend fun broadcastEnvelope(
        envelope: ProtocolEnvelope,
        excludeAddress: String? = null,
        excludeDeviceId: String? = null,
    ): Int = sendMutex.withLock {
        if (!BluetoothPermissionHelper.hasConnectPermission(context)) return@withLock 0
        val allAddresses = (clientGatts.keys + serverSubscribedDevices.keys).toSet()
        val seenDevices = mutableSetOf<String>()
        var sentCount = 0
        for (addr in allAddresses) {
            if (addr == excludeAddress) continue
            val devId = deviceIdByAddress[addr]
            if (devId != null && devId == excludeDeviceId) continue
            if (devId != null && !seenDevices.add(devId)) continue
            if (sendEnvelopeToAddressLocked(addr, envelope)) {
                sentCount++
            }
        }
        sentCount
    }

    @SuppressLint("MissingPermission")
    private suspend fun sendEnvelopeToAddressLocked(
        address: String,
        envelope: ProtocolEnvelope,
    ): Boolean {
        val jsonBytes = envelopeAdapter.toJson(envelope).toByteArray(Charsets.UTF_8)
        if (jsonBytes.size > ZeroSignalProtocol.MAX_ENVELOPE_BYTES) return false

        val mtu = negotiatingMtus[address] ?: 23
        val maxChunkPayload = (mtu - 3).coerceAtLeast(20)
        val frames = ZeroSignalProtocol.chunkPayload(jsonBytes, maxChunkPayload)

        // Prefer outbound client GATT write to peer's RX characteristic
        val gatt = clientGatts[address]
        val rxChar = txCharacteristics[address]
        if (gatt != null && rxChar != null) {
            for (frame in frames) {
                val ok = writeCharacteristicCompat(gatt, rxChar, frame)
                if (!ok) return false
                delay(18L)
            }
            return true
        }

        // Fallback: notify peer subscribed to our GATT server TX characteristic
        val server = gattServer
        val subscribed = serverSubscribedDevices[address]
        val serverTx = server?.getService(ZeroSignalProtocol.SERVICE_UUID)
            ?.getCharacteristic(ZeroSignalProtocol.CHAR_TX_UUID)
        if (server != null && subscribed != null && serverTx != null) {
            for (frame in frames) {
                val ok = notifyCharacteristicCompat(server, subscribed, serverTx, frame)
                if (!ok) return false
                delay(18L)
            }
            return true
        }

        return false
    }

    fun isPeerReachable(deviceId: String): Boolean {
        val address = addressByDeviceId[deviceId] ?: return false
        return clientGatts.containsKey(address) || serverSubscribedDevices.containsKey(address)
    }

    fun registerHelloIdentity(envelope: ProtocolEnvelope, fromAddress: String, rssi: Int? = null) {
        val hello = try {
            helloAdapter.fromJson(envelope.payloadJson)
        } catch (_: Exception) {
            null
        } ?: return

        val wasNewHandshake = !addressByDeviceId.containsKey(envelope.senderDeviceId)
        addressByDeviceId[envelope.senderDeviceId] = fromAddress
        deviceIdByAddress[fromAddress] = envelope.senderDeviceId

        val existing = peersByAddress[fromAddress]
        val updated = NearbyPeer(
            deviceId = envelope.senderDeviceId,
            bluetoothAddress = fromAddress,
            username = hello.username,
            avatarId = hello.avatarId,
            publicKeyBase64 = envelope.senderPublicKey,
            ecdhPublicKeyBase64 = hello.ecdhPublicKey,
            platform = hello.platform,
            rssi = rssi ?: existing?.rssi ?: -70,
            lastSeenAt = System.currentTimeMillis(),
            acceptsInvites = hello.acceptsInvites,
            acceptsDirectMessages = hello.acceptsDirectMessages,
            publicRooms = hello.publicRooms,
            connectionState = PeerConnectionState.HANDSHAKE_DONE,
            isBlocked = existing?.isBlocked ?: false,
        )
        peersByAddress[fromAddress] = updated
        emitPeers()

        // Immediately echo our HELLO back so both devices learn each other's verified identity
        val now = System.currentTimeMillis()
        val lastSent = lastHelloReplyMs[fromAddress] ?: 0L
        if (now - lastSent > 15_000L) {
            lastHelloReplyMs[fromAddress] = now
            val reply = helloEnvelopeProvider?.invoke()
            if (reply != null) {
                scope.launch {
                    sendMutex.withLock {
                        sendEnvelopeToAddressLocked(fromAddress, reply)
                    }
                }
            }
        }

        if (wasNewHandshake) {
            _newPeerHandshaked.tryEmit(envelope.senderDeviceId)
        }
        _transportStatus.update { it.copy(connectedPeerCount = activeUniquePeerCount()) }
    }

    fun markPeerBlocked(deviceId: String, blocked: Boolean) {
        val address = addressByDeviceId[deviceId] ?: return
        val existing = peersByAddress[address] ?: return
        peersByAddress[address] = existing.copy(isBlocked = blocked)
        emitPeers()
    }

    @SuppressLint("MissingPermission")
    fun stopAll() {
        stopScanning()
        stopAdvertising()
        pruneJob?.cancel()
        mtuFallbackJobs.values.forEach { it.cancel() }
        mtuFallbackJobs.clear()
        if (BluetoothPermissionHelper.hasConnectPermission(context)) {
            clientGatts.values.forEach { gatt ->
                try {
                    gatt.disconnect()
                    gatt.close()
                } catch (_: Exception) {
                }
            }
            try {
                gattServer?.close()
            } catch (_: Exception) {
            }
        }
        clientGatts.clear()
        txCharacteristics.clear()
        serverSubscribedDevices.clear()
        gattServer = null
        refreshRadioState()
    }

    fun release() {
        stopAll()
        if (receiverRegistered) {
            try {
                context.unregisterReceiver(bluetoothStateReceiver)
            } catch (_: Exception) {
            }
            receiverRegistered = false
        }
    }

    private fun activeUniquePeerCount(): Int {
        val addresses = (clientGatts.keys + serverSubscribedDevices.keys).toSet()
        return addresses.map { addr -> deviceIdByAddress[addr] ?: addr }.toSet().size
    }

    private fun startPruneLoop() {
        pruneJob?.cancel()
        pruneJob = scope.launch {
            while (true) {
                delay(12_000L)
                val now = System.currentTimeMillis()
                val staleKeys = peersByAddress.entries
                    .filter { (addr, peer) ->
                        !clientGatts.containsKey(addr) &&
                            !serverSubscribedDevices.containsKey(addr) &&
                            now - peer.lastSeenAt > ZeroSignalProtocol.STALE_PEER_TIMEOUT_MS
                    }
                    .map { it.key }
                if (staleKeys.isNotEmpty()) {
                    staleKeys.forEach { key ->
                        val removed = peersByAddress.remove(key)
                        deviceIdByAddress.remove(key)
                        removed?.let { addressByDeviceId.remove(it.deviceId) }
                    }
                    emitPeers()
                }
            }
        }
    }

    private fun updatePeerState(address: String, state: PeerConnectionState) {
        val existing = peersByAddress[address] ?: return
        peersByAddress[address] = existing.copy(connectionState = state, lastSeenAt = System.currentTimeMillis())
        emitPeers()
        _transportStatus.update { it.copy(connectedPeerCount = activeUniquePeerCount()) }
    }

    private fun emitPeers() {
        _nearbyPeers.value = peersByAddress.values
            .distinctBy { it.deviceId }
            .sortedByDescending { it.lastSeenAt }
    }

    private fun handleIncomingFrameBytes(fromAddress: String, bytes: ByteArray) {
        val reassembler = reassemblyBuffers.getOrPut(fromAddress) { FrameReassembler() }
        val fullPayload = reassembler.append(bytes) ?: return
        val json = try {
            String(fullPayload, Charsets.UTF_8)
        } catch (_: Exception) {
            return
        }
        val envelope = try {
            envelopeAdapter.fromJson(json)
        } catch (_: Exception) {
            return
        } ?: return

        // Ignore packets originated by ourselves that looped back across the mesh
        if (localDeviceId.isNotEmpty() && envelope.senderDeviceId == localDeviceId) return

        // Replay / duplicate protection
        synchronized(seenEventIds) {
            if (seenEventIds.containsKey(envelope.eventId)) return
            seenEventIds[envelope.eventId] = envelope.timestamp
            if (seenEventIds.size > 512) {
                val oldest = seenEventIds.keys.firstOrNull()
                if (oldest != null) seenEventIds.remove(oldest)
            }
        }

        _incomingEnvelopes.tryEmit(IncomingFrame(envelope = envelope, fromAddress = fromAddress))
    }

    @Suppress("DEPRECATION")
    private fun writeCharacteristicCompat(
        gatt: BluetoothGatt,
        characteristic: BluetoothGattCharacteristic,
        value: ByteArray,
    ): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                gatt.writeCharacteristic(
                    characteristic,
                    value,
                    BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE,
                ) == android.bluetooth.BluetoothStatusCodes.SUCCESS
            } else {
                characteristic.writeType = BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
                characteristic.value = value
                gatt.writeCharacteristic(characteristic)
            }
        } catch (_: Exception) {
            false
        }
    }

    @Suppress("DEPRECATION")
    private fun notifyCharacteristicCompat(
        server: BluetoothGattServer,
        device: BluetoothDevice,
        characteristic: BluetoothGattCharacteristic,
        value: ByteArray,
    ): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                server.notifyCharacteristicChanged(device, characteristic, false, value) ==
                    android.bluetooth.BluetoothStatusCodes.SUCCESS
            } else {
                characteristic.value = value
                server.notifyCharacteristicChanged(device, characteristic, false)
            }
        } catch (_: Exception) {
            false
        }
    }

    private val scanCallback = object : ScanCallback() {
        @SuppressLint("MissingPermission")
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val device = result.device ?: return
            val address = device.address ?: return
            val targetUuid = ParcelUuid(ZeroSignalProtocol.SERVICE_UUID)
            val record = result.scanRecord
            val serviceData = record?.getServiceData(targetUuid)
            val decoded = ZeroSignalProtocol.decodeServiceData(serviceData)
            val hasMatchingServiceUuid = record?.serviceUuids?.contains(targetUuid) == true
            if (decoded == null && !hasMatchingServiceUuid) return

            // Ignore self if reflected
            if (decoded != null && localDeviceId.isNotEmpty() && localDeviceId.startsWith(decoded.deviceIdPrefix)) return

            val existing = peersByAddress[address]
            val peerId = existing?.deviceId
                ?: decoded?.deviceIdPrefix
                ?: "ble-${address.replace(":", "").lowercase()}"
            addressByDeviceId.putIfAbsent(peerId, address)
            deviceIdByAddress.putIfAbsent(address, peerId)
            val peer = (existing ?: NearbyPeer(
                deviceId = peerId,
                bluetoothAddress = address,
                username = null,
                avatarId = "avatar_signal_cyan",
                publicKeyBase64 = null,
                ecdhPublicKeyBase64 = null,
                rssi = result.rssi,
                lastSeenAt = System.currentTimeMillis(),
            )).copy(
                rssi = result.rssi,
                lastSeenAt = System.currentTimeMillis(),
            )
            peersByAddress[address] = peer
            emitPeers()

            if (existing == null) {
                connectToPeer(peer)
            }
        }

        override fun onScanFailed(errorCode: Int) {
            _transportStatus.update {
                it.copy(
                    discoveryState = DiscoveryState.ERROR,
                    lastError = "BLE scan failed (code $errorCode)",
                )
            }
        }
    }

    private val advertiseCallback = object : AdvertiseCallback() {
        override fun onStartSuccess(settingsInEffect: AdvertiseSettings?) {
            usedAdvertiseFallback = false
            _transportStatus.update {
                it.copy(
                    advertisingState = AdvertisingState.ADVERTISING,
                    lastError = null,
                )
            }
        }

        override fun onStartFailure(errorCode: Int) {
            if (errorCode == ADVERTISE_FAILED_ALREADY_STARTED) {
                _transportStatus.update {
                    it.copy(
                        advertisingState = AdvertisingState.ADVERTISING,
                        lastError = null,
                    )
                }
                return
            }
            if (errorCode == ADVERTISE_FAILED_DATA_TOO_LARGE && !usedAdvertiseFallback) {
                usedAdvertiseFallback = true
                startUuidOnlyFallbackAdvertising()
                return
            }
            val reason = when (errorCode) {
                ADVERTISE_FAILED_DATA_TOO_LARGE -> "BLE advertising data too large (code 1)"
                ADVERTISE_FAILED_TOO_MANY_ADVERTISERS -> "Too many active BLE advertisers (code 2)"
                ADVERTISE_FAILED_INTERNAL_ERROR -> "Bluetooth stack internal error (code 4)"
                ADVERTISE_FAILED_FEATURE_UNSUPPORTED -> "BLE advertising unsupported on this device (code 5)"
                else -> "BLE advertising failed (code $errorCode)"
            }
            _transportStatus.update {
                it.copy(
                    advertisingState = AdvertisingState.ERROR,
                    lastError = reason,
                )
            }
        }
    }

    private val gattClientCallback = object : BluetoothGattCallback() {
        @SuppressLint("MissingPermission")
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            val address = gatt.device.address
            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> {
                    mtuFallbackJobs[address]?.cancel()
                    // Fallback if OEM Bluetooth stack stalls requestMtu callback
                    mtuFallbackJobs[address] = scope.launch {
                        delay(1_200L)
                        try {
                            gatt.discoverServices()
                        } catch (_: Exception) {
                        }
                    }
                    try {
                        gatt.requestMtu(512)
                    } catch (_: Exception) {
                        mtuFallbackJobs[address]?.cancel()
                        try {
                            gatt.discoverServices()
                        } catch (_: Exception) {
                        }
                    }
                }
                BluetoothProfile.STATE_DISCONNECTED -> {
                    mtuFallbackJobs.remove(address)?.cancel()
                    clientGatts.remove(address)
                    txCharacteristics.remove(address)
                    try {
                        gatt.close()
                    } catch (_: Exception) {
                    }
                    updatePeerState(address, PeerConnectionState.DISCONNECTED)
                }
            }
        }

        @SuppressLint("MissingPermission")
        override fun onMtuChanged(gatt: BluetoothGatt, mtu: Int, status: Int) {
            val address = gatt.device.address
            mtuFallbackJobs.remove(address)?.cancel()
            negotiatingMtus[address] = mtu
            try {
                gatt.discoverServices()
            } catch (_: Exception) {
            }
        }

        @SuppressLint("MissingPermission")
        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) return
            val address = gatt.device.address
            val service = gatt.getService(ZeroSignalProtocol.SERVICE_UUID) ?: return
            val rxChar = service.getCharacteristic(ZeroSignalProtocol.CHAR_RX_UUID)
            val txChar = service.getCharacteristic(ZeroSignalProtocol.CHAR_TX_UUID)
            if (rxChar != null) {
                txCharacteristics[address] = rxChar
            }
            if (txChar != null) {
                try {
                    gatt.setCharacteristicNotification(txChar, true)
                    val cccd = txChar.getDescriptor(ZeroSignalProtocol.CCCD_UUID)
                    if (cccd != null) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            gatt.writeDescriptor(cccd, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
                        } else {
                            @Suppress("DEPRECATION")
                            cccd.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                            @Suppress("DEPRECATION")
                            gatt.writeDescriptor(cccd)
                        }
                    }
                } catch (_: Exception) {
                }
            }

            // Send signed HELLO envelope to complete identity handshake
            val hello = helloEnvelopeProvider?.invoke()
            if (hello != null && rxChar != null) {
                scope.launch {
                    delay(120L)
                    sendMutex.withLock {
                        sendEnvelopeToAddressLocked(address, hello)
                    }
                }
            }
        }

        @Deprecated("Legacy API callback for API < 33")
        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
        ) {
            if (characteristic.uuid == ZeroSignalProtocol.CHAR_TX_UUID) {
                @Suppress("DEPRECATION")
                val data = characteristic.value ?: return
                handleIncomingFrameBytes(gatt.device.address, data)
            }
        }

        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray,
        ) {
            if (characteristic.uuid == ZeroSignalProtocol.CHAR_TX_UUID) {
                handleIncomingFrameBytes(gatt.device.address, value)
            }
        }
    }

    private val gattServerCallback = object : BluetoothGattServerCallback() {
        override fun onConnectionStateChange(device: BluetoothDevice, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                serverSubscribedDevices.remove(device.address)
                updatePeerState(device.address, PeerConnectionState.DISCONNECTED)
            }
        }

        @SuppressLint("MissingPermission")
        override fun onDescriptorWriteRequest(
            device: BluetoothDevice,
            requestId: Int,
            descriptor: BluetoothGattDescriptor,
            preparedWrite: Boolean,
            responseNeeded: Boolean,
            offset: Int,
            value: ByteArray?,
        ) {
            if (descriptor.uuid == ZeroSignalProtocol.CCCD_UUID) {
                serverSubscribedDevices[device.address] = device
                _transportStatus.update { it.copy(connectedPeerCount = activeUniquePeerCount()) }
                if (responseNeeded) {
                    gattServer?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, 0, value)
                }
            }
        }

        @SuppressLint("MissingPermission")
        override fun onCharacteristicWriteRequest(
            device: BluetoothDevice,
            requestId: Int,
            characteristic: BluetoothGattCharacteristic,
            preparedWrite: Boolean,
            responseNeeded: Boolean,
            offset: Int,
            value: ByteArray?,
        ) {
            if (characteristic.uuid == ZeroSignalProtocol.CHAR_RX_UUID && value != null) {
                handleIncomingFrameBytes(device.address, value)
            }
            if (responseNeeded) {
                gattServer?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, 0, null)
            }
        }

        @SuppressLint("MissingPermission")
        override fun onCharacteristicReadRequest(
            device: BluetoothDevice,
            requestId: Int,
            offset: Int,
            characteristic: BluetoothGattCharacteristic,
        ) {
            if (characteristic.uuid == ZeroSignalProtocol.CHAR_IDENTITY_UUID) {
                val hello = helloEnvelopeProvider?.invoke()
                val bytes = if (hello != null) {
                    envelopeAdapter.toJson(hello).toByteArray(Charsets.UTF_8)
                } else {
                    ByteArray(0)
                }
                val slice = if (offset < bytes.size) bytes.copyOfRange(offset, bytes.size) else ByteArray(0)
                gattServer?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, offset, slice)
            } else {
                gattServer?.sendResponse(device, requestId, BluetoothGatt.GATT_FAILURE, 0, null)
            }
        }
    }

    private class FrameReassembler {
        private var expectedTotal = -1
        private val buffer = ByteArrayOutputStream()
        private var lastFrameSeq = -1

        @Synchronized
        fun append(frame: ByteArray): ByteArray? {
            if (frame.size < ZeroSignalProtocol.CHUNK_HEADER_SIZE) return null
            val bb = ByteBuffer.wrap(frame)
            val seq = bb.short.toInt() and 0xFFFF
            val total = bb.short.toInt() and 0xFFFF
            val len = bb.short.toInt() and 0xFFFF
            if (total == 0 || len > frame.size - ZeroSignalProtocol.CHUNK_HEADER_SIZE) {
                reset()
                return null
            }
            if (seq == 0) {
                buffer.reset()
                expectedTotal = total
                lastFrameSeq = -1
            } else if (total != expectedTotal || seq != lastFrameSeq + 1) {
                reset()
                return null
            }
            buffer.write(frame, ZeroSignalProtocol.CHUNK_HEADER_SIZE, len)
            lastFrameSeq = seq
            return if (seq == expectedTotal - 1) {
                val result = buffer.toByteArray()
                reset()
                result
            } else {
                null
            }
        }

        private fun reset() {
            expectedTotal = -1
            lastFrameSeq = -1
            buffer.reset()
        }
    }

    companion object {
        private const val TAG = "ZeroSignalBLE"
    }
}
