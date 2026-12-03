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
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

data class McElieceKeyPairBytes(
    val variant: McElieceVariant,
    val publicKey: ByteArray,
    val secretKey: ByteArray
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
        plaintext: ByteArray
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
        }.toString(4)
    }

    fun decryptFromJson(
        jsonString: String,
        secretKeyProvider: (McElieceVariant) -> ByteArray
    ): Pair<McElieceVariant, ByteArray> {
        val json = JSONObject(jsonString)
        val algId = json.getString("algorithm")
        val variant = McElieceVariant.fromId(algId)
            ?: throw IllegalArgumentException("Unknown algorithm in JSON: $algId")

        val secretKeyBytes = secretKeyProvider(variant)
        val base64Payload = json.getString("ciphertext").trim()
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
        return variant to plaintext
    }

    private fun deriveAesKey(sharedSecret: ByteArray, algorithmId: String): ByteArray {
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update("ClassicMcEliece-$algorithmId".toByteArray(Charsets.UTF_8))
        digest.update(sharedSecret)
        return digest.digest()
    }
}
