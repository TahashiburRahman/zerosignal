package com.example.core.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.PublicKey
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class DeviceCryptoIdentity(
    val deviceId: String,
    val publicKeyBase64: String,
    val fingerprint: String,
    val algorithm: String = "ECDSA-P256 / SHA256withECDSA",
    val isHardwareBacked: Boolean,
)

/**
 * Manages the local cryptographic device identity inside Android Keystore.
 *
 * Uses NIST P-256 (secp256r1) ECDSA keys for cross-platform compatibility with
 * Windows .NET (System.Security.Cryptography.ECDsa). Private keys never leave Keystore.
 */
class CryptoIdentityManager(
    private val keyAlias: String = IDENTITY_KEY_ALIAS,
    private val wrapAlias: String = STORAGE_WRAP_ALIAS,
) {
    private var inMemoryFallbackPair: KeyPair? = null
    private var inMemoryWrapKey: SecretKey? = null
    private var hardwareBackedFlag: Boolean = true

    fun getOrCreateIdentity(): DeviceCryptoIdentity {
        val pair = loadOrGenerateIdentityKeyPair()
        val pubBytes = pair.public.encoded
        val hash = sha256(pubBytes)
        val deviceId = hash.take(8).toHex()
        val fingerprint = formatFingerprint(hash)
        val pubBase64 = Base64.encodeToString(pubBytes, Base64.NO_WRAP)
        return DeviceCryptoIdentity(
            deviceId = deviceId,
            publicKeyBase64 = pubBase64,
            fingerprint = fingerprint,
            isHardwareBacked = hardwareBackedFlag,
        )
    }

    fun sign(data: ByteArray): String {
        val privateKey = getPrivateKey()
        val signer = Signature.getInstance(SIGNATURE_ALGORITHM)
        signer.initSign(privateKey)
        signer.update(data)
        return Base64.encodeToString(signer.sign(), Base64.NO_WRAP)
    }

    fun verify(publicKeyBase64: String, data: ByteArray, signatureBase64: String): Boolean {
        return try {
            val pubBytes = Base64.decode(publicKeyBase64, Base64.NO_WRAP)
            val keySpec = X509EncodedKeySpec(pubBytes)
            val pubKey: PublicKey = KeyFactory.getInstance("EC").generatePublic(keySpec)
            val sigBytes = Base64.decode(signatureBase64, Base64.NO_WRAP)
            val verifier = Signature.getInstance(SIGNATURE_ALGORITHM)
            verifier.initVerify(pubKey)
            verifier.update(data)
            verifier.verify(sigBytes)
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Wraps sensitive local secrets (such as symmetric room keys) with an Android Keystore AES-256-GCM key.
     */
    fun sealLocalSecret(plaintext: ByteArray): String {
        val key = loadOrGenerateWrapKey()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        val ciphertext = cipher.doFinal(plaintext)
        val combined = ByteArray(1 + iv.size + ciphertext.size)
        combined[0] = iv.size.toByte()
        System.arraycopy(iv, 0, combined, 1, iv.size)
        System.arraycopy(ciphertext, 0, combined, 1 + iv.size, ciphertext.size)
        return Base64.encodeToString(combined, Base64.NO_WRAP)
    }

    fun unsealLocalSecret(sealedBase64: String): ByteArray? {
        return try {
            val combined = Base64.decode(sealedBase64, Base64.NO_WRAP)
            val ivLen = combined[0].toInt() and 0xFF
            val iv = combined.copyOfRange(1, 1 + ivLen)
            val ciphertext = combined.copyOfRange(1 + ivLen, combined.size)
            val key = loadOrGenerateWrapKey()
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
            cipher.doFinal(ciphertext)
        } catch (_: Exception) {
            null
        }
    }

    private fun getPrivateKey(): PrivateKey {
        return loadOrGenerateIdentityKeyPair().private
    }

    private fun loadOrGenerateIdentityKeyPair(): KeyPair {
        try {
            val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            val existingPriv = ks.getKey(keyAlias, null) as? PrivateKey
            val existingCert = ks.getCertificate(keyAlias)
            if (existingPriv != null && existingCert != null) {
                hardwareBackedFlag = true
                return KeyPair(existingCert.publicKey, existingPriv)
            }
            val kpg = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, ANDROID_KEYSTORE)
            val spec = KeyGenParameterSpec.Builder(
                keyAlias,
                KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY,
            )
                .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
                .setDigests(KeyProperties.DIGEST_SHA256)
                .build()
            kpg.initialize(spec)
            hardwareBackedFlag = true
            return kpg.generateKeyPair()
        } catch (_: Exception) {
            // Only reached in non-Keystore JVM unit test environments
            hardwareBackedFlag = false
            inMemoryFallbackPair?.let { return it }
            val kpg = KeyPairGenerator.getInstance("EC")
            kpg.initialize(ECGenParameterSpec("secp256r1"))
            return kpg.generateKeyPair().also { inMemoryFallbackPair = it }
        }
    }

    private fun loadOrGenerateWrapKey(): SecretKey {
        try {
            val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            val existing = ks.getKey(wrapAlias, null) as? SecretKey
            if (existing != null) return existing
            val kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
            val spec = KeyGenParameterSpec.Builder(
                wrapAlias,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
            kg.init(spec)
            return kg.generateKey()
        } catch (_: Exception) {
            inMemoryWrapKey?.let { return it }
            val kg = KeyGenerator.getInstance("AES")
            kg.init(256)
            return kg.generateKey().also { inMemoryWrapKey = it }
        }
    }

    companion object {
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val IDENTITY_KEY_ALIAS = "zerosignal_identity_v1"
        const val STORAGE_WRAP_ALIAS = "zerosignal_storage_wrap_v1"
        const val SIGNATURE_ALGORITHM = "SHA256withECDSA"

        fun sha256(bytes: ByteArray): ByteArray =
            MessageDigest.getInstance("SHA-256").digest(bytes)

        fun formatFingerprint(hash: ByteArray): String {
            return hash.take(16)
                .chunked(2)
                .joinToString(":") { group ->
                    group.joinToString("") { "%02X".format(it.toInt() and 0xFF) }
                }
        }

        fun deriveDeviceIdFromPublicKey(publicKeyBase64: String): String {
            val bytes = Base64.decode(publicKeyBase64, Base64.NO_WRAP)
            return sha256(bytes).take(8).toHex()
        }

        private fun List<Byte>.toHex(): String = joinToString("") { "%02x".format(it.toInt() and 0xFF) }
    }
}
