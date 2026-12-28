package com.example.core.security

import android.util.Base64
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

data class SealedEnvelope(
    val ivBase64: String,
    val ciphertextBase64: String,
)

/**
 * Standard cryptographic primitives for ZeroSignal E2E messaging:
 * - Room keys: 256-bit random symmetric key encrypted with AES-256-GCM
 * - Direct session keys: ECDH P-256 key agreement -> HKDF-SHA256 -> AES-256-GCM
 *
 * Uses strictly standard JCA APIs compatible with Windows .NET cryptography.
 */
object SessionCipher {
    private const val GCM_IV_LENGTH = 12
    private const val GCM_TAG_BITS = 128
    private const val AES_KEY_BYTES = 32
    private val secureRandom = SecureRandom()

    fun generateRoomKey(): ByteArray {
        val key = ByteArray(AES_KEY_BYTES)
        secureRandom.nextBytes(key)
        return key
    }

    fun generateEcdhKeyPair(): KeyPair {
        val kpg = KeyPairGenerator.getInstance("EC")
        kpg.initialize(ECGenParameterSpec("secp256r1"), secureRandom)
        return kpg.generateKeyPair()
    }

    fun exportPublicKeyBase64(keyPair: KeyPair): String =
        Base64.encodeToString(keyPair.public.encoded, Base64.NO_WRAP)

    fun deriveSharedSessionKey(
        localEcdhPair: KeyPair,
        peerEcdhPublicKeyBase64: String,
        contextInfo: String = "ZeroSignal-v1-Direct",
    ): ByteArray {
        val peerBytes = Base64.decode(peerEcdhPublicKeyBase64, Base64.NO_WRAP)
        val peerKey = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(peerBytes))
        val ka = KeyAgreement.getInstance("ECDH")
        ka.init(localEcdhPair.private)
        ka.doPhase(peerKey, true)
        val sharedSecret = ka.generateSecret()
        return hkdfSha256(
            ikm = sharedSecret,
            salt = "ZeroSignalSaltV1".toByteArray(Charsets.UTF_8),
            info = contextInfo.toByteArray(Charsets.UTF_8),
            length = AES_KEY_BYTES,
        )
    }

    fun encryptAesGcm(key: ByteArray, plaintext: ByteArray, aad: ByteArray? = null): SealedEnvelope {
        val iv = ByteArray(GCM_IV_LENGTH)
        secureRandom.nextBytes(iv)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
        if (aad != null) cipher.updateAAD(aad)
        val ciphertext = cipher.doFinal(plaintext)
        return SealedEnvelope(
            ivBase64 = Base64.encodeToString(iv, Base64.NO_WRAP),
            ciphertextBase64 = Base64.encodeToString(ciphertext, Base64.NO_WRAP),
        )
    }

    fun decryptAesGcm(
        key: ByteArray,
        ivBase64: String,
        ciphertextBase64: String,
        aad: ByteArray? = null,
    ): ByteArray? {
        return try {
            val iv = Base64.decode(ivBase64, Base64.NO_WRAP)
            val ct = Base64.decode(ciphertextBase64, Base64.NO_WRAP)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(GCM_TAG_BITS, iv))
            if (aad != null) cipher.updateAAD(aad)
            cipher.doFinal(ct)
        } catch (_: Exception) {
            null
        }
    }

    private fun hkdfSha256(ikm: ByteArray, salt: ByteArray, info: ByteArray, length: Int): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(salt, "HmacSHA256"))
        val prk = mac.doFinal(ikm)

        mac.init(SecretKeySpec(prk, "HmacSHA256"))
        mac.update(info)
        mac.update(1.toByte())
        val okm = mac.doFinal()
        return okm.copyOf(length)
    }
}
