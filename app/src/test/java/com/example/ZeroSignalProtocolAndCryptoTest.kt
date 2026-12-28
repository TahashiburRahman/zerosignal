package com.example

import com.example.core.protocol.ProtocolEnvelope
import com.example.core.protocol.ZeroSignalProtocol
import com.example.core.security.CryptoIdentityManager
import com.example.core.security.SessionCipher
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ZeroSignalProtocolAndCryptoTest {

    @Test
    fun bleServiceData_encodesAndDecodesWithoutLeakingUsername_includingMeshRelayFlag() {
        val deviceId = "a1b2c3d4e5f60708"
        val caps = (
            ZeroSignalProtocol.CAP_BLE_GATT.toInt() or
                ZeroSignalProtocol.CAP_DIRECT_CHAT.toInt() or
                ZeroSignalProtocol.CAP_MESH_RELAY.toInt()
            ).toByte()
        val encoded = ZeroSignalProtocol.encodeServiceData(deviceId, caps)
        assertEquals(10, encoded.size)

        // Verify legacy BLE 31-byte packet budget:
        // Primary packet: Flags (3B) + 128-bit Service UUID (18B) = 21B <= 31B
        val primaryAdvertiseBytes = 3 + (2 + 16)
        assertTrue(primaryAdvertiseBytes <= 31)
        // Scan response packet: 128-bit Service Data (2B header + 16B UUID + 10B beacon) = 28B <= 31B
        val scanResponseBytes = 2 + 16 + encoded.size
        assertTrue(scanResponseBytes <= 31)

        val decoded = ZeroSignalProtocol.decodeServiceData(encoded)
        assertNotNull(decoded)
        assertEquals(ZeroSignalProtocol.PROTOCOL_VERSION, decoded!!.version)
        assertEquals(deviceId, decoded.deviceIdPrefix)
        assertTrue(decoded.supportsGatt)
        assertTrue(decoded.acceptsDirectChat)
        assertTrue(decoded.supportsMeshRelay)
        assertFalse(decoded.supportsRfcomm)
    }

    @Test
    fun chunkPayload_splitsAndPreservesBytes() {
        val payload = ByteArray(150) { (it % 256).toByte() }
        val frames = ZeroSignalProtocol.chunkPayload(payload, maxPayloadPerFrame = 26)
        assertTrue(frames.size > 1)
        val reconstructed = mutableListOf<Byte>()
        frames.forEach { frame ->
            reconstructed.addAll(frame.drop(ZeroSignalProtocol.CHUNK_HEADER_SIZE))
        }
        assertArrayEquals(payload, reconstructed.toByteArray())
    }

    @Test
    fun ecdsaIdentity_signsCanonicalEnvelopeAndRejectsTampering() {
        val manager = CryptoIdentityManager(keyAlias = "test_id_1", wrapAlias = "test_wrap_1")
        val id = manager.getOrCreateIdentity()
        assertEquals(16, id.deviceId.length)

        val bytes = ZeroSignalProtocol.canonicalSignableBytes(
            version = 1,
            type = ZeroSignalProtocol.TYPE_ROOM_EVENT,
            eventId = "evt-123",
            senderDeviceId = id.deviceId,
            recipientDeviceId = null,
            roomId = "room-1",
            timestamp = 1700000000000L,
            payloadJson = """{"eventType":"ROOM_CREATED"}""",
        )
        val signature = manager.sign(bytes)
        assertTrue(manager.verify(id.publicKeyBase64, bytes, signature))

        val tampered = ZeroSignalProtocol.canonicalSignableBytes(
            version = 1,
            type = ZeroSignalProtocol.TYPE_ROOM_EVENT,
            eventId = "evt-123",
            senderDeviceId = id.deviceId,
            recipientDeviceId = null,
            roomId = "room-1",
            timestamp = 1700000000000L,
            payloadJson = """{"eventType":"MEMBER_REMOVED"}""",
        )
        assertFalse(manager.verify(id.publicKeyBase64, tampered, signature))
    }

    @Test
    fun multiHopRelay_preservesEcdsaSignatureAcrossHopsAndStopsAtTtlOne() {
        val manager = CryptoIdentityManager(keyAlias = "test_mesh_id", wrapAlias = "test_mesh_wrap")
        val id = manager.getOrCreateIdentity()
        val payloadJson = """{"messageId":"b1","channelTag":"alert","senderUsername":"Echo","senderAvatarId":"avatar_signal_cyan","text":"Need power bank"}"""
        val timestamp = 1700000001000L

        val signBytes = ZeroSignalProtocol.canonicalSignableBytes(
            version = ZeroSignalProtocol.PROTOCOL_VERSION,
            type = ZeroSignalProtocol.TYPE_MESH_BROADCAST,
            eventId = "b1",
            senderDeviceId = id.deviceId,
            recipientDeviceId = null,
            roomId = null,
            timestamp = timestamp,
            payloadJson = payloadJson,
        )
        val sig = manager.sign(signBytes)

        var current: ProtocolEnvelope? = ProtocolEnvelope(
            type = ZeroSignalProtocol.TYPE_MESH_BROADCAST,
            eventId = "b1",
            senderDeviceId = id.deviceId,
            senderPublicKey = id.publicKeyBase64,
            timestamp = timestamp,
            payloadJson = payloadJson,
            signature = sig,
            ttl = 3,
            hopCount = 0,
        )

        // Hop 1: ttl 3 -> 2, hopCount 0 -> 1
        current = ZeroSignalProtocol.nextHopCopy(current!!)
        assertNotNull(current)
        assertEquals(2, current!!.ttl)
        assertEquals(1, current.hopCount)
        assertTrue(
            manager.verify(
                current.senderPublicKey,
                ZeroSignalProtocol.canonicalSignableBytes(
                    current.version,
                    current.type,
                    current.eventId,
                    current.senderDeviceId,
                    current.recipientDeviceId,
                    current.roomId,
                    current.timestamp,
                    current.payloadJson,
                ),
                current.signature,
            ),
        )

        // Tampering payload during relay MUST fail signature check
        val tampered = current.copy(payloadJson = payloadJson.replace("power bank", "spoofed"))
        assertFalse(
            manager.verify(
                tampered.senderPublicKey,
                ZeroSignalProtocol.canonicalSignableBytes(
                    tampered.version,
                    tampered.type,
                    tampered.eventId,
                    tampered.senderDeviceId,
                    tampered.recipientDeviceId,
                    tampered.roomId,
                    tampered.timestamp,
                    tampered.payloadJson,
                ),
                tampered.signature,
            ),
        )

        // Hop 2: ttl 2 -> 1, hopCount 1 -> 2
        current = ZeroSignalProtocol.nextHopCopy(current)
        assertNotNull(current)
        assertEquals(1, current!!.ttl)
        assertEquals(2, current.hopCount)

        // Hop 3: ttl 1 -> STOP (null)
        assertNull(ZeroSignalProtocol.nextHopCopy(current))
    }

    @Test
    fun roomKeyGrant_ecdhWrappingRoundTrip() {
        val adminEcdh = SessionCipher.generateEcdhKeyPair()
        val inviteeEcdh = SessionCipher.generateEcdhKeyPair()
        val realRoomKey = SessionCipher.generateRoomKey()
        val roomId = "room-mesh-42"

        val adminGrantKey = SessionCipher.deriveSharedSessionKey(
            localEcdhPair = adminEcdh,
            peerEcdhPublicKeyBase64 = SessionCipher.exportPublicKeyBase64(inviteeEcdh),
            contextInfo = "ZeroSignal-v1-RoomKeyGrant",
        )
        val wrapped = SessionCipher.encryptAesGcm(
            key = adminGrantKey,
            plaintext = realRoomKey,
            aad = roomId.toByteArray(Charsets.UTF_8),
        )

        val inviteeGrantKey = SessionCipher.deriveSharedSessionKey(
            localEcdhPair = inviteeEcdh,
            peerEcdhPublicKeyBase64 = SessionCipher.exportPublicKeyBase64(adminEcdh),
            contextInfo = "ZeroSignal-v1-RoomKeyGrant",
        )
        val unwrapped = SessionCipher.decryptAesGcm(
            key = inviteeGrantKey,
            ivBase64 = wrapped.ivBase64,
            ciphertextBase64 = wrapped.ciphertextBase64,
            aad = roomId.toByteArray(Charsets.UTF_8),
        )
        assertArrayEquals(realRoomKey, unwrapped)

        // Wrong roomId AAD must reject decryption
        val wrongRoom = SessionCipher.decryptAesGcm(
            key = inviteeGrantKey,
            ivBase64 = wrapped.ivBase64,
            ciphertextBase64 = wrapped.ciphertextBase64,
            aad = "room-other".toByteArray(Charsets.UTF_8),
        )
        assertNull(wrongRoom)
    }

    @Test
    fun ecdhAndAesGcm_roundTripAndAadCheck() {
        val alice = SessionCipher.generateEcdhKeyPair()
        val bob = SessionCipher.generateEcdhKeyPair()

        val aliceKey = SessionCipher.deriveSharedSessionKey(alice, SessionCipher.exportPublicKeyBase64(bob))
        val bobKey = SessionCipher.deriveSharedSessionKey(bob, SessionCipher.exportPublicKeyBase64(alice))
        assertArrayEquals(aliceKey, bobKey)

        val plaintext = "Zero signal. Direct encrypted message.".toByteArray(Charsets.UTF_8)
        val aad = "peer-room-aad".toByteArray(Charsets.UTF_8)
        val sealed = SessionCipher.encryptAesGcm(aliceKey, plaintext, aad)

        val decrypted = SessionCipher.decryptAesGcm(bobKey, sealed.ivBase64, sealed.ciphertextBase64, aad)
        assertArrayEquals(plaintext, decrypted)

        val wrongAad = SessionCipher.decryptAesGcm(bobKey, sealed.ivBase64, sealed.ciphertextBase64, "wrong".toByteArray())
        assertNull(wrongAad)
    }
}
