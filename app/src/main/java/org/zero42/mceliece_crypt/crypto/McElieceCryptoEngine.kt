package org.zero42.mceliece_crypt.crypto

import android.util.Base64
import org.bouncycastle.pqc.crypto.cmce.CMCEKEMExtractor
import org.bouncycastle.pqc.crypto.cmce.CMCEKEMGenerator
import org.bouncycastle.pqc.crypto.cmce.CMCEKeyGenerationParameters
import org.bouncycastle.pqc.crypto.cmce.CMCEKeyPairGenerator
import org.bouncycastle.pqc.crypto.cmce.CMCEPrivateKeyParameters
import org.bouncycastle.pqc.crypto.cmce.CMCEPublicKeyParameters
import org.json.JSONObject
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.security.SecureRandom
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

data class McElieceKeyPairBytes(
    val variant: McElieceVariant,
    val publicKey: ByteArray,
    val secretKey: ByteArray
)

data class JsonOutputOptions(
    val includeCipherSha256: Boolean = true,
    val includeCipherSha1: Boolean = true,
    val includeEncryptDate: Boolean = true
)

data class DecryptResult(
    val variant: McElieceVariant,
    val plaintext: ByteArray,
    val verifiedChecks: List<String>
)

object McElieceCryptoEngine {

    private const val GCM_IV_LENGTH = 12
    private const val GCM_TAG_BITS = 128

    fun generateKeyPair(variant: McElieceVariant): McElieceKeyPairBytes {
        val generator = CMCEKeyPairGenerator()
        generator.init(CMCEKeyGenerationParameters(SecureRandom(), variant.params))
        val pair = generator.generateKeyPair()
        val pubParams = pair.public as CMCEPublicKeyParameters
        val privParams = pair.private as CMCEPrivateKeyParameters
        return McElieceKeyPairBytes(
            variant = variant,
            publicKey = pubParams.encoded,
            secretKey = privParams.encoded
        )
    }

    fun encryptToJson(
        variant: McElieceVariant,
        publicKeyBytes: ByteArray,
        plaintext: ByteArray,
        options: JsonOutputOptions = JsonOutputOptions()
    ): String {
        val random = SecureRandom()
        val pubParams = CMCEPublicKeyParameters(variant.params, publicKeyBytes)

        val kemGenerator = CMCEKEMGenerator(random)
        val secretWithEncap = kemGenerator.generateEncapsulated(pubParams)
        val sharedSecret = secretWithEncap.secret
        val kemCiphertext = secretWithEncap.encapsulation

        val aesKeyBytes = deriveAesKey(sharedSecret, variant.id)
        secretWithEncap.destroy()

        val iv = ByteArray(GCM_IV_LENGTH).also { random.nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            Cipher.ENCRYPT_MODE,
            SecretKeySpec(aesKeyBytes, "AES"),
            GCMParameterSpec(GCM_TAG_BITS, iv)
        )
        val aesCiphertext = cipher.doFinal(plaintext)

        val packed = ByteBuffer.allocate(4 + kemCiphertext.size + iv.size + aesCiphertext.size)
            .putInt(kemCiphertext.size)
            .put(kemCiphertext)
            .put(iv)
            .put(aesCiphertext)
            .array()

        val base64Payload = Base64.encodeToString(packed, Base64.NO_WRAP)

        return JSONObject().apply {
            put("algorithm", variant.id)
            put("ciphertext", base64Payload)
            if (options.includeCipherSha256) {
                put("cipher_sha256", computeHashHex("SHA-256", base64Payload))
            }
            if (options.includeCipherSha1) {
                put("cipher_sha1", computeHashHex("SHA-1", base64Payload))
            }
            if (options.includeEncryptDate) {
                val utcNow = DateTimeFormatter.ISO_INSTANT.format(
                    Instant.now().truncatedTo(ChronoUnit.MILLIS)
                )
                put("encrypt_date", utcNow)
            }
        }.toString(4)
    }

    fun decryptFromJson(
        jsonString: String,
        requireHash: Boolean = false,
        secretKeyProvider: (McElieceVariant) -> ByteArray
    ): DecryptResult {
        val json = JSONObject(jsonString)
        val algId = json.getString("algorithm")
        val variant = McElieceVariant.fromId(algId)
            ?: throw IllegalArgumentException("Unknown algorithm in JSON: $algId")

        val base64Payload = json.getString("ciphertext").trim()
        val verifiedChecks = mutableListOf<String>()

        val hasSha256 = json.has("cipher_sha256") && !json.isNull("cipher_sha256") &&
            json.getString("cipher_sha256").isNotBlank()
        val hasSha1 = json.has("cipher_sha1") && !json.isNull("cipher_sha1") &&
            json.getString("cipher_sha1").isNotBlank()

        if (requireHash && !hasSha256 && !hasSha1) {
            throw SecurityException(
                "Hash verification required: JSON contains neither cipher_sha256 nor cipher_sha1"
            )
        }

        // 1. Проверка cipher_sha256 при наличии
        if (hasSha256) {
            val expectedSha256 = json.getString("cipher_sha256").trim()
            val actualSha256 = computeHashHex("SHA-256", base64Payload)
            if (!expectedSha256.equals(actualSha256, ignoreCase = true)) {
                throw SecurityException(
                    "cipher_sha256 mismatch!\nExpected: $expectedSha256\nActual: $actualSha256"
                )
            }
            verifiedChecks.add("SHA-256 OK")
        }

        // 2. Проверка cipher_sha1 при наличии
        if (hasSha1) {
            val expectedSha1 = json.getString("cipher_sha1").trim()
            val actualSha1 = computeHashHex("SHA-1", base64Payload)
            if (!expectedSha1.equals(actualSha1, ignoreCase = true)) {
                throw SecurityException(
                    "cipher_sha1 mismatch!\nExpected: $expectedSha1\nActual: $actualSha1"
                )
            }
            verifiedChecks.add("SHA-1 OK")
        }

        // 3. Проверка и парсинг encrypt_date (UTC) при наличии
        if (json.has("encrypt_date") && !json.isNull("encrypt_date")) {
            val rawDate = json.getString("encrypt_date").trim()
            val parsedInstant = try {
                Instant.parse(rawDate)
            } catch (e: Exception) {
                throw IllegalArgumentException("Invalid UTC encrypt_date format: $rawDate")
            }
            verifiedChecks.add("UTC: ${DateTimeFormatter.ISO_INSTANT.format(parsedInstant)}")
        }

        val secretKeyBytes = secretKeyProvider(variant)
        val packed = Base64.decode(base64Payload, Base64.DEFAULT)

        val buffer = ByteBuffer.wrap(packed)
        require(buffer.remaining() > 4 + GCM_IV_LENGTH) { "Corrupted ciphertext" }

        val kemLen = buffer.int
        require(kemLen > 0 && kemLen <= buffer.remaining() - GCM_IV_LENGTH) {
            "Invalid KEM header length"
        }

        val kemCiphertext = ByteArray(kemLen).also { buffer.get(it) }
        val iv = ByteArray(GCM_IV_LENGTH).also { buffer.get(it) }
        val aesCiphertext = ByteArray(buffer.remaining()).also { buffer.get(it) }

        val privParams = CMCEPrivateKeyParameters(variant.params, secretKeyBytes)
        val extractor = CMCEKEMExtractor(privParams)
        val sharedSecret = extractor.extractSecret(kemCiphertext)

        val aesKeyBytes = deriveAesKey(sharedSecret, variant.id)
        sharedSecret.fill(0)

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            Cipher.DECRYPT_MODE,
            SecretKeySpec(aesKeyBytes, "AES"),
            GCMParameterSpec(GCM_TAG_BITS, iv)
        )
        val plaintext = cipher.doFinal(aesCiphertext)
        return DecryptResult(
            variant = variant,
            plaintext = plaintext,
            verifiedChecks = verifiedChecks
        )
    }

    private fun computeHashHex(algorithm: String, text: String): String {
        val digest = MessageDigest.getInstance(algorithm)
        return digest.digest(text.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
    }

    private fun deriveAesKey(sharedSecret: ByteArray, algorithmId: String): ByteArray {
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update("ClassicMcEliece-$algorithmId".toByteArray(Charsets.UTF_8))
        digest.update(sharedSecret)
        return digest.digest()
    }
}
