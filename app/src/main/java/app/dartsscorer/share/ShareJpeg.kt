package app.dartsscorer.share

/** The client's half of the endpoint's *Shape* check: a JPEG with no APP1 (EXIF or XMP) segment before its scan. */
object ShareJpeg {
    private const val MARKER = 0xFF
    private const val SOI = 0xD8
    private const val APP1 = 0xE1
    private const val SOS = 0xDA
    private const val EOI = 0xD9

    fun isClean(bytes: ByteArray): Boolean {
        if (bytes.size < 4 || bytes.u(0) != MARKER || bytes.u(1) != SOI) return false
        var at = 2
        while (at + 4 <= bytes.size) {
            if (bytes.u(at) != MARKER) return false
            val marker = bytes.u(at + 1)
            if (marker == MARKER) {
                at += 1
                continue
            }
            if (marker == SOS) return true
            if (marker == APP1 || marker == EOI) return false
            val length = (bytes.u(at + 2) shl 8) or bytes.u(at + 3)
            if (length < 2) return false
            at += 2 + length
        }
        return false
    }

    private fun ByteArray.u(at: Int): Int = this[at].toInt() and 0xFF
}
