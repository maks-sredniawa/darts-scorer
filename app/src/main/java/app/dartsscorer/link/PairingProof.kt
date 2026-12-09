package app.dartsscorer.link

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

const val NONCE_BYTES = 16

/** A camera's proof and a Remote's are made under different labels, so neither is ever valid as the other. */
const val CAMERA_PROOF = "pair"
const val REMOTE_PROOF = "remote"

/**
 * `HMAC-SHA256(token, label ‖ nonce ‖ camera fingerprint ‖ player fingerprint)` (ADR-0009,
 * decision 4). The camera fingerprint is the one the TLS session presented, so a relay that swaps
 * certificates cannot reuse a proof. A Remote's proof is the same MAC under [REMOTE_PROOF], over the
 * Hub's fingerprint and then the Remote's (ADR-0010, decision 5).
 */
fun pairingProof(
    token: String,
    nonce: ByteArray,
    cameraFingerprint: String,
    playerFingerprint: String,
    label: String = CAMERA_PROOF,
): ByteArray {
    val mac = Mac.getInstance("HmacSHA256")
    mac.init(SecretKeySpec(token.hexToBytes(), "HmacSHA256"))
    mac.update(label.toByteArray(Charsets.US_ASCII))
    mac.update(nonce)
    mac.update(cameraFingerprint.uppercase().toByteArray(Charsets.US_ASCII))
    mac.update(playerFingerprint.uppercase().toByteArray(Charsets.US_ASCII))
    return mac.doFinal()
}

fun proofHolds(
    proof: ByteArray?,
    token: String,
    nonce: ByteArray,
    cameraFingerprint: String,
    playerFingerprint: String,
    label: String = CAMERA_PROOF,
): Boolean =
    proof != null &&
        MessageDigest.isEqual(proof, pairingProof(token, nonce, cameraFingerprint, playerFingerprint, label))

fun remoteProof(
    token: String,
    nonce: ByteArray,
    hubFingerprint: String,
    remoteFingerprint: String,
): ByteArray = pairingProof(token, nonce, hubFingerprint, remoteFingerprint, REMOTE_PROOF)

fun remoteProofHolds(
    proof: ByteArray?,
    token: String,
    nonce: ByteArray,
    hubFingerprint: String,
    remoteFingerprint: String,
): Boolean = proofHolds(proof, token, nonce, hubFingerprint, remoteFingerprint, REMOTE_PROOF)

fun freshNonce(random: SecureRandom = SecureRandom()): ByteArray = ByteArray(NONCE_BYTES).also(random::nextBytes)

/** A fresh 128-bit pairing token, as the QR carries it: 32 uppercase hex digits. */
fun freshToken(random: SecureRandom = SecureRandom()): String = ByteArray(16).also(random::nextBytes).toHex()

fun ByteArray.toHex(): String = joinToString("") { "%02X".format(it) }

private fun String.hexToBytes(): ByteArray = chunked(2).map { it.toInt(16).toByte() }.toByteArray()
