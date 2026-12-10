package app.dartsscorer.share

import java.net.URI
import java.net.URISyntaxException

/**
 * The share route's guard (ADR-0011 decision 4): the only place a [ShareClient] can be pointed, so
 * nothing but `https` on [HOST] is reached. The link's own guard is `isLocalPeer`, untouched by this one.
 */
class ShareEndpoint private constructor(
    val url: String,
) {
    companion object {
        const val URL = "https://share.maksforge.com"
        const val HOST = "share.maksforge.com"

        val production = ShareEndpoint(URL)

        /** [url] when it is the endpoint, or a staging one the debug build names in [stagingShareHosts]. */
        fun of(url: String): ShareEndpoint {
            require(allows(url, setOf(HOST) + stagingShareHosts)) { "not the share endpoint: $url" }
            return ShareEndpoint(url)
        }

        /** An origin alone: `https`, one of [hosts] exactly, the default port, no user, path, query or fragment. */
        internal fun allows(
            url: String,
            hosts: Set<String>,
        ): Boolean {
            val uri =
                try {
                    URI(url)
                } catch (e: URISyntaxException) {
                    return false
                }
            return uri.scheme == "https" &&
                uri.host in hosts &&
                uri.port == -1 &&
                uri.rawUserInfo == null &&
                uri.rawPath.isNullOrEmpty() &&
                uri.rawQuery == null &&
                uri.rawFragment == null
        }
    }
}
