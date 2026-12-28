package com.example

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
    fun bleServiceData_encodesAndDecodesWithoutLeakingUsername() {
        val deviceId = "a1b2c3d4e5f60708"
        val caps = (ZeroSignalProtocol.CAP_BLE_GATT.toInt() or ZeroSignalProtocol.CAP_DIRECT_CHAT.toInt()).toByte()
        val encoded = ZeroSignalProtocol.encodeServiceData(deviceId, caps)
        assertEquals(10, encoded.size)

        val decoded = ZeroSignalProtocol.decodeServiceData(encoded)
        assertNotNull(decoded)
        assertEquals(ZeroSignalProtocol.PROTOCOL_VERSION, decoded!!.version)
        assertEquals(deviceId, decoded.deviceIdPrefix)
        assertTrue(decoded.supportsGatt)
        assertTrue(decoded.acceptsDirectChat)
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
