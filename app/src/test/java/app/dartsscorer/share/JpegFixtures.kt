package app.dartsscorer.share

private fun segment(
    marker: Int,
    content: ByteArray,
): ByteArray =
    byteArrayOf(0xFF.toByte(), marker.toByte(), ((content.size + 2) shr 8).toByte(), (content.size + 2).toByte()) +
        content

private val SOI = byteArrayOf(0xFF.toByte(), 0xD8.toByte())
private val EOI = byteArrayOf(0xFF.toByte(), 0xD9.toByte())
private val JFIF = segment(0xE0, "JFIF".toByteArray() + byteArrayOf(0, 1, 1, 0, 0, 1, 0, 1, 0, 0))
private val FRAME = segment(0xC0, byteArrayOf(8, 0x05, 0x00, 0x08, 0x00, 1, 1, 0x11, 0))

/** The segments `Bitmap.compress` writes, in their order, with [payload] standing in for the scan. */
internal fun cleanJpeg(payload: ByteArray = ByteArray(16)): ByteArray =
    SOI + JFIF + FRAME + segment(0xDA, byteArrayOf(1, 1, 0, 0, 0x3F, 0)) + payload + EOI

/** A camera's JPEG: an EXIF APP1 segment, GPS and all, before the frame. */
internal fun jpegWithExif(): ByteArray =
    SOI + segment(0xE1, "Exif".toByteArray() + byteArrayOf(0, 0) + "GPS".toByteArray()) + FRAME +
        segment(0xDA, byteArrayOf(1, 1, 0, 0, 0x3F, 0)) + ByteArray(16) + EOI
