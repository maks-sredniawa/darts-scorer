package app.dartsscorer.share

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.SecureRandom
import javax.net.ssl.HttpsURLConnection

/** A word the Worker puts in its refusal header (`phase-S.md` §5). */
enum class Refusal(
    val word: String,
) {
    Paused("paused"),
    Full("full"),
    Rate("rate"),
    DeleteRate("delete-rate"),
    DeleteFull("delete-full"),
    Conflict("conflict"),
    Invalid("invalid"),
}

sealed interface ShareAnswer {
    /** `201` to an upload, `204` to a delete. */
    data object Done : ShareAnswer

    /** The Worker's own refusal: it wrote nothing. */
    data class Refused(
        val refusal: Refusal,
        val status: Int,
    ) : ShareAnswer

    /**
     * No answer that can be trusted: a timeout, a lost connection, or a status without the Worker's
     * header (Cloudflare's own page, a proxy, a captive portal). [status] is null when none came.
     */
    data class NoAnswer(
        val status: Int?,
    ) : ShareAnswer
}

/**
 * `POST /v1/photos` and `DELETE /v1/photos/{id}` on a [ShareEndpoint], over the platform's
 * `HttpsURLConnection` with the system's trust store and no pinning (ADR-0011 decision 4). Each call is
 * one attempt: nothing is retried here, and the upload streams in fixed-length mode so the
 * connection cannot replay it either.
 */
class ShareClient internal constructor(
    private val endpoint: ShareEndpoint,
    private val connect: (URL) -> HttpURLConnection,
) {
    constructor(endpoint: ShareEndpoint) : this(endpoint, { url -> url.openConnection() as HttpsURLConnection })

    /** [labels] carry the receipt's id and delete hash, as [ShareLabels] writes them. */
    suspend fun upload(
        photo: ByteArray,
        labels: String,
    ): ShareAnswer {
        require(ShareJpeg.isClean(photo)) { "the Photo is not a JPEG without metadata" }
        val boundary = "darts-" + ByteArray(BOUNDARY_BYTES).also(SecureRandom()::nextBytes).hex()
        val body = multipart(boundary, labels, photo)
        return exchange(URL("${endpoint.url}$PHOTOS"), "POST", HttpURLConnection.HTTP_CREATED) {
            setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            setFixedLengthStreamingMode(body.size.toLong())
            doOutput = true
            outputStream.use { it.write(body) }
        }
    }

    suspend fun delete(receipt: ShareReceipt): ShareAnswer =
        exchange(URL("${endpoint.url}$PHOTOS/${receipt.id}"), "DELETE", HttpURLConnection.HTTP_NO_CONTENT) {
            setRequestProperty(TOKEN_HEADER, receipt.token)
        }

    private suspend fun exchange(
        url: URL,
        method: String,
        success: Int,
        send: HttpURLConnection.() -> Unit,
    ): ShareAnswer =
        withContext(Dispatchers.IO) {
            val connection = connect(url)
            try {
                connection.requestMethod = method
                connection.instanceFollowRedirects = false
                connection.useCaches = false
                connection.connectTimeout = CONNECT_TIMEOUT_MILLIS
                connection.readTimeout = READ_TIMEOUT_MILLIS
                // The platform's default names the phone's model and Android version, which §2 keeps out.
                connection.setRequestProperty("User-Agent", USER_AGENT)
                connection.send()
                val status = connection.responseCode
                val refusal = Refusal.entries.firstOrNull { it.word == connection.getHeaderField(REFUSAL_HEADER) }
                when {
                    refusal != null && status >= HttpURLConnection.HTTP_BAD_REQUEST ->
                        ShareAnswer.Refused(refusal, status)
                    status == success -> ShareAnswer.Done
                    else -> ShareAnswer.NoAnswer(status)
                }
            } catch (e: IOException) {
                ShareAnswer.NoAnswer(null)
            } finally {
                connection.disconnect()
            }
        }

    private fun multipart(
        boundary: String,
        labels: String,
        photo: ByteArray,
    ): ByteArray {
        val labelsPart =
            "--$boundary\r\n" +
                "Content-Disposition: form-data; name=\"labels\"\r\n" +
                "Content-Type: application/json\r\n\r\n" +
                labels +
                "\r\n"
        val photoHead =
            "--$boundary\r\n" +
                "Content-Disposition: form-data; name=\"photo\"; filename=\"photo.jpg\"\r\n" +
                "Content-Type: image/jpeg\r\n\r\n"
        val end = "\r\n--$boundary--\r\n"
        return labelsPart.toByteArray() + photoHead.toByteArray() + photo + end.toByteArray()
    }

    companion object {
        const val REFUSAL_HEADER = "Darts-Share-Refusal"
        const val TOKEN_HEADER = "Darts-Share-Token"
        private const val PHOTOS = "/v1/photos"
        private const val USER_AGENT = "DartsScorer"
        private const val BOUNDARY_BYTES = 16
        private const val CONNECT_TIMEOUT_MILLIS = 10_000
        private const val READ_TIMEOUT_MILLIS = 20_000
    }
}
