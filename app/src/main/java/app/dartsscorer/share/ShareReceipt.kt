package app.dartsscorer.share

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID

/**
 * What the phone keeps of one Sent Photo (ADR-0011): its id, of which a row shows the first eight
 * characters as the code, and the 256-bit token that deletes it. The endpoint only ever holds the
 * token's [deleteHash].
 */
data class ShareReceipt(
    val id: String,
    val token: String,
) {
    init {
        require(ID.matches(id)) { "not a lowercase UUID" }
        require(TOKEN.matches(token)) { "not 64 lowercase hex digits" }
    }

    val code: String get() = id.take(CODE_LENGTH)

    /** SHA-256 of the token's 32 bytes, not of its hex: what the endpoint compares a `DELETE`'s token with. */
    val deleteHash: String get() = MessageDigest.getInstance("SHA-256").digest(token.hexBytes()).hex()

    override fun toString(): String = "ShareReceipt($id)"

    companion object {
        const val CODE_LENGTH = 8
        private const val TOKEN_BYTES = 32
        private val ID = Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")
        private val TOKEN = Regex("[0-9a-f]{64}")

        fun fresh(random: SecureRandom = SecureRandom()): ShareReceipt =
            ShareReceipt(UUID.randomUUID().toString(), ByteArray(TOKEN_BYTES).also(random::nextBytes).hex())
    }
}

internal fun ByteArray.hex(): String = joinToString("") { "%02x".format(it) }

private fun String.hexBytes(): ByteArray = chunked(2).map { it.toInt(16).toByte() }.toByteArray()
