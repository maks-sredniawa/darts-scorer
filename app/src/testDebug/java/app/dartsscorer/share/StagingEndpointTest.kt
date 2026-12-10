package app.dartsscorer.share

import org.junit.Assert.assertEquals
import org.junit.Test

class StagingEndpointTest {
    @Test
    fun `the debug build reaches the staging Worker, and only on https`() {
        assertEquals(STAGING_SHARE_URL, ShareEndpoint.of(STAGING_SHARE_URL).url)
        assertEquals(false, ShareEndpoint.allows(STAGING_SHARE_URL.replace("https", "http"), stagingShareHosts))
    }
}
