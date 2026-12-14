package app.grapheneos.apps.core

import android.util.Base64
import java.security.GeneralSecurityException
import java.security.KeyFactory
import java.security.PublicKey
import java.security.Signature
import java.security.spec.X509EncodedKeySpec

// Signify binary public key format (42 bytes):
// 2 byte algorithm ("Ed")
// 8 byte key id
// 32 byte raw Ed25519 public key
//
// Signify binary signature format (74 bytes):
// 2 byte algorithm ("Ed")
// 8 byte key id
// 64 byte Ed25519 signature

private const val PUBLIC_KEY_SIZE = 42
private const val SIGNATURE_SIZE = 74

private const val ALGORITHM_END = 2
private const val KEY_ID_END = 10

private const val ALGORITHM = "Ed"

// RFC 8410 ASN.1 SubjectPublicKeyInfo header for a 32-byte raw Ed25519 public key
private val ED25519_SPKI_PREFIX = byteArrayOf(
    0x30, 0x2a, 0x30, 0x05, 0x06, 0x03, 0x2b, 0x65, 0x70, 0x03, 0x21, 0x00,
)

class FileVerifier(base64SignifyPublicKey: String) {

    private val keyId: ByteArray
    private val publicKey: PublicKey

    init {
        val decodedKey = Base64.decode(base64SignifyPublicKey.trim(), Base64.DEFAULT)
        if (decodedKey.size != PUBLIC_KEY_SIZE) {
            throw GeneralSecurityException("Invalid key size: ${decodedKey.size}")
        }
        val algorithm = String(decodedKey.copyOfRange(0, ALGORITHM_END))
        if (algorithm != ALGORITHM) {
            throw GeneralSecurityException("Invalid public key algorithm")
        }
        keyId = decodedKey.copyOfRange(ALGORITHM_END, KEY_ID_END)
        val rawKey = decodedKey.copyOfRange(KEY_ID_END, PUBLIC_KEY_SIZE)
        val spki = ED25519_SPKI_PREFIX + rawKey
        publicKey = KeyFactory.getInstance("Ed25519").generatePublic(X509EncodedKeySpec(spki))
    }

    fun verifySignature(message: ByteArray, base64SignifySignature: String) {
        val decodedSignature = Base64.decode(base64SignifySignature.trim(), Base64.DEFAULT)
        if (decodedSignature.size != SIGNATURE_SIZE) {
            throw GeneralSecurityException("invalid signature size: ${decodedSignature.size}")
        }

        val algorithm = String(decodedSignature.copyOfRange(0, ALGORITHM_END))
        if (algorithm != ALGORITHM) {
            throw GeneralSecurityException("Invalid public key algorithm. Expected \"Ed\" but got \"$algorithm\"")
        }
        if (!keyId.contentEquals(decodedSignature.copyOfRange(ALGORITHM_END, KEY_ID_END))) {
            throw GeneralSecurityException("signature key id does not match public key")
        }
        val signature = decodedSignature.copyOfRange(KEY_ID_END, SIGNATURE_SIZE)

        val verifier = Signature.getInstance("Ed25519")
        verifier.initVerify(publicKey)
        verifier.update(message)

        if (!verifier.verify(signature)) {
            throw GeneralSecurityException("signature failed verification")
        }
    }
}
