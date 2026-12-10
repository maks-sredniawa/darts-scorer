package app.dartsscorer.camera

/** Which phone a pairing code joins, by its prefix: a Mounted camera's, or a Remote's (ADR-0010, decision 5). */
enum class PairingKind(
    val prefix: String,
) {
    CAMERA("DARTSSCORER"),
    REMOTE("DARTSREMOTE"),
}

/** What a scanned or pasted code is, to the parser expecting [PairingKind]s of one kind. */
sealed interface PairingCode {
    data class Valid(
        val payload: PairingPayload,
    ) : PairingCode

    /** A well-formed code for the other kind of pairing, so the screen can say which. */
    data class OtherKind(
        val kind: PairingKind,
    ) : PairingCode

    data object Invalid : PairingCode
}

/**
 * What the Player's phone's pairing QR carries, and the same thing as one line of text to paste
 * (ADR-0009, decision 4; `phase-G.md` D10): a protocol version, the Player's phone's certificate
 * fingerprint and a one-time token.
 *
 * Uppercase hex and colons only, so the QR fits ZXing's alphanumeric mode and the pasted line has no
 * character a messaging app would rewrite.
 */
data class PairingPayload(
    val version: Int,
    /** SHA-256 of the Player's phone's certificate, 64 uppercase hex digits. */
    val fingerprint: String,
    /** The 128-bit one-time token, 32 uppercase hex digits. Never logged. */
    val token: String,
    val kind: PairingKind = PairingKind.CAMERA,
) {
    fun encode(): String = listOf(kind.prefix, version, fingerprint, token).joinToString(SEPARATOR)

    override fun toString(): String = "PairingPayload(kind=$kind, version=$version, fingerprint=$fingerprint)"

    companion object {
        const val VERSION = 1
        private const val SEPARATOR = ":"
        private const val FINGERPRINT_DIGITS = 64
        private const val TOKEN_DIGITS = 32
        private val WHITESPACE = Regex("\\s+")
        private val HEX = Regex("[0-9A-F]+")

        /** A Mounted camera's code: [read] for [PairingKind.CAMERA], null for anything else. */
        fun parse(text: String): PairingPayload? = (read(text, PairingKind.CAMERA) as? PairingCode.Valid)?.payload

        /**
         * The one parser for a scanned QR and a pasted code, of the [expected] kind. Whitespace and line
         * breaks anywhere are dropped, since a share target may wrap the line; anything else that is not
         * exactly this app's payload at [VERSION] is [PairingCode.Invalid], and a valid code of the other
         * kind is named, not just refused.
         */
        fun read(
            text: String,
            expected: PairingKind,
        ): PairingCode {
            val payload = parseAny(text) ?: return PairingCode.Invalid
            return if (payload.kind == expected) PairingCode.Valid(payload) else PairingCode.OtherKind(payload.kind)
        }

        private fun parseAny(text: String): PairingPayload? {
            val parts = text.replace(WHITESPACE, "").uppercase().split(SEPARATOR)
            if (parts.size != 4) return null
            val kind = PairingKind.entries.firstOrNull { it.prefix == parts[0] } ?: return null
            val version = parts[1].toIntOrNull()?.takeIf { it == VERSION } ?: return null
            val fingerprint = parts[2].takeIf { it.isHex(FINGERPRINT_DIGITS) } ?: return null
            val token = parts[3].takeIf { it.isHex(TOKEN_DIGITS) } ?: return null
            return PairingPayload(version, fingerprint, token, kind)
        }

        private fun String.isHex(digits: Int) = length == digits && HEX.matches(this)
    }
}
