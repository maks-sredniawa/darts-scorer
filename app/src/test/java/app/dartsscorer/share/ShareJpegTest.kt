package app.dartsscorer.share

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ShareJpegTest {
    @Test
    fun `a JPEG with no APP1 before its scan is clean`() = assertTrue(ShareJpeg.isClean(cleanJpeg()))

    @Test
    fun `EXIF, a PNG, a truncated file and nothing are not`() {
        assertFalse(ShareJpeg.isClean(jpegWithExif()))
        assertFalse(
            ShareJpeg.isClean(
                byteArrayOf(0x89.toByte(), 'P'.code.toByte(), 'N'.code.toByte(), 'G'.code.toByte(), 0x0D, 0x0A),
            ),
        )
        assertFalse(ShareJpeg.isClean(cleanJpeg().copyOf(12)))
        assertFalse(ShareJpeg.isClean(ByteArray(0)))
    }
}
