package app.dartsscorer.share

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.URI

/** ADR-0011 decision 4: one URL, `https` on its host, and nothing else reachable for sharing. */
class ShareEndpointTest {
    private val only = setOf(ShareEndpoint.HOST)

    @Test
    fun `the one URL is https on ADR-0011's host`() {
        val url = URI(ShareEndpoint.URL)
        assertEquals("https", url.scheme)
        assertEquals("share.maksforge.com", url.host)
        assertEquals(ShareEndpoint.URL, ShareEndpoint.production.url)
        assertTrue(ShareEndpoint.allows(ShareEndpoint.URL, only))
    }

    @Test
    fun `anything else is refused`() {
        listOf(
            "http://share.maksforge.com",
            "https://maksforge.com",
            "https://share.maksforge.com.example.com",
            "https://evilshare.maksforge.com",
            "https://share.maksforge.com:8443",
            "https://user@share.maksforge.com",
            "https://share.maksforge.com/v1/photos",
            "https://share.maksforge.com?next=x",
            "https://192.168.1.10",
            "share.maksforge.com",
            "https://share maksforge.com",
        ).forEach { url -> assertFalse(url, ShareEndpoint.allows(url, only)) }
    }

    @Test(expected = IllegalArgumentException::class)
    fun `the client cannot be pointed anywhere else`() {
        ShareEndpoint.of("https://example.com")
    }
}
