package org.zero42.mceliece_crypt.crypto

import org.bouncycastle.pqc.crypto.cmce.CMCEParameters

enum class McElieceVariant(
    val id: String,
    val displayName: String,
    val params: CMCEParameters
) {
    MCELIECE_348864("348864", "mceliece348864", CMCEParameters.mceliece348864r3),
    MCELIECE_348864F("348864f", "mceliece348864f (fast)", CMCEParameters.mceliece348864fr3),
    MCELIECE_460896("460896", "mceliece460896", CMCEParameters.mceliece460896r3),
    MCELIECE_460896F("460896f", "mceliece460896f (fast)", CMCEParameters.mceliece460896fr3),
    MCELIECE_6688128("6688128", "mceliece6688128", CMCEParameters.mceliece6688128r3),
    MCELIECE_6688128F("6688128f", "mceliece6688128f (fast)", CMCEParameters.mceliece6688128fr3),
    MCELIECE_6960119("6960119", "mceliece6960119", CMCEParameters.mceliece6960119r3),
    MCELIECE_6960119F("6960119f", "mceliece6960119f (fast)", CMCEParameters.mceliece6960119fr3),
    MCELIECE_8192128("8192128", "mceliece8192128", CMCEParameters.mceliece8192128r3),
    MCELIECE_8192128F("8192128f", "mceliece8192128f (fast)", CMCEParameters.mceliece8192128fr3);

    companion object {
        fun fromId(id: String): McElieceVariant? {
            val normalized = id.trim().lowercase().removePrefix("mceliece-")
            return entries.find { it.id.equals(normalized, ignoreCase = true) }
        }
    }
}
