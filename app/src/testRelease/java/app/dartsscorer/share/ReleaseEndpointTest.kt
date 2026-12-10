package app.dartsscorer.share

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The release build names no staging host, so its guard lets the share route reach the endpoint alone. */
class ReleaseEndpointTest {
    @Test
    fun `no staging host is allowed`() {
        assertTrue(stagingShareHosts.isEmpty())
        val refused =
            runCatching { ShareEndpoint.of("https://darts-scorer-share-staging.maksforge-account.workers.dev") }
        assertTrue(refused.exceptionOrNull() is IllegalArgumentException)
        assertEquals(ShareEndpoint.URL, ShareEndpoint.of(ShareEndpoint.URL).url)
    }
}
