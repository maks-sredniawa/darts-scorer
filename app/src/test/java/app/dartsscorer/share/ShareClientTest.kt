package app.dartsscorer.share

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.URL

/** The client against a local fake of the Worker, reached over plain HTTP in place of the endpoint's TLS. */
class ShareClientTest {
    private class Seen(
        val method: String,
        val path: String,
        val headers: Map<String, List<String>>,
        val body: ByteArray,
    ) {
        fun header(name: String): String? =
            headers.entries
                .firstOrNull { it.key.equals(name, ignoreCase = true) }
                ?.value
                ?.single()
    }

    private val seen = mutableListOf<Seen>()
    private var reply: (HttpExchange) -> Unit = { it.sendResponseHeaders(201, -1) }
    private val server =
        HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/") { exchange ->
                seen +=
                    Seen(
                        exchange.requestMethod,
                        exchange.requestURI.path,
                        exchange.requestHeaders.toMap(),
                        exchange.requestBody.readBytes(),
                    )
                reply(exchange)
                exchange.close()
            }
            start()
        }

    private val client = clientTo(server.address.port)

    @After fun tearDown() = server.stop(0)

    private fun clientTo(port: Int) =
        ShareClient(ShareEndpoint.production) { url ->
            assertEquals(ShareEndpoint.HOST, url.host)
            assertEquals("https", url.protocol)
            URL("http://127.0.0.1:$port${url.file}").openConnection() as HttpURLConnection
        }

    private fun refuse(
        status: Int,
        word: String?,
    ): (HttpExchange) -> Unit =
        { exchange ->
            word?.let { exchange.responseHeaders.add(ShareClient.REFUSAL_HEADER, it) }
            val body = """{"refusal":"${word ?: "none"}"}""".toByteArray()
            exchange.sendResponseHeaders(status, body.size.toLong())
            exchange.responseBody.use { it.write(body) }
        }

    @Test
    fun `an upload is one multipart POST of the labels and the Photo's bytes, sized up front, naming no phone`() {
        val photo = cleanJpeg(payload = ByteArray(300) { it.toByte() })
        val labels = """{"id":"x"}"""
        assertEquals(ShareAnswer.Done, runBlocking { client.upload(photo, labels) })
        val post = seen.single()
        assertEquals("POST", post.method)
        assertEquals("/v1/photos", post.path)
        assertEquals(post.body.size.toString(), post.header("Content-Length"))
        assertNull(post.header("Transfer-Encoding"))
        assertEquals("DartsScorer", post.header("User-Agent"))
        val parts = multipart(post)
        assertEquals(listOf("labels", "photo"), parts.map { it.first })
        assertEquals(labels, String(parts[0].second, Charsets.ISO_8859_1))
        assertArrayEquals(photo, parts[1].second)
    }

    @Test
    fun `a refusal is the Worker's only when its header says so`() {
        reply = refuse(503, "paused")
        assertEquals(ShareAnswer.Refused(Refusal.Paused, 503), upload())
        reply = refuse(429, "rate")
        assertEquals(ShareAnswer.Refused(Refusal.Rate, 429), upload())
        reply = refuse(409, "conflict")
        assertEquals(ShareAnswer.Refused(Refusal.Conflict, 409), upload())
        reply = refuse(503, null)
        assertEquals(ShareAnswer.NoAnswer(503), upload())
        reply = refuse(429, null)
        assertEquals(ShareAnswer.NoAnswer(429), upload())
        reply = refuse(503, "maintenance")
        assertEquals(ShareAnswer.NoAnswer(503), upload())
        reply = { exchange -> exchange.sendResponseHeaders(200, -1) }
        assertEquals(ShareAnswer.NoAnswer(200), upload())
    }

    @Test
    fun `a redirect is not followed`() {
        reply = { exchange ->
            exchange.responseHeaders.add("Location", "http://127.0.0.1:${server.address.port}/elsewhere")
            exchange.sendResponseHeaders(302, -1)
        }
        assertEquals(ShareAnswer.NoAnswer(302), upload())
        assertEquals(listOf("/v1/photos"), seen.map { it.path })
    }

    @Test
    fun `no connection is no answer, so the receipt stays unconfirmed`() {
        val closed = ServerSocket(0).use { it.localPort }
        assertEquals(ShareAnswer.NoAnswer(null), runBlocking { clientTo(closed).upload(cleanJpeg(), "{}") })
    }

    @Test
    fun `a Photo carrying metadata is never sent`() {
        val result = runCatching { runBlocking { client.upload(jpegWithExif(), "{}") } }
        assertTrue(result.exceptionOrNull() is IllegalArgumentException)
        assertTrue(seen.isEmpty())
    }

    @Test
    fun `a delete names the id in the path and the token in its header, and 204 is done`() {
        val receipt = ShareReceipt.fresh()
        reply = { it.sendResponseHeaders(204, -1) }
        assertEquals(ShareAnswer.Done, runBlocking { client.delete(receipt) })
        val delete = seen.single()
        assertEquals("DELETE", delete.method)
        assertEquals("/v1/photos/${receipt.id}", delete.path)
        assertEquals(receipt.token, delete.header(ShareClient.TOKEN_HEADER))
        reply = refuse(429, "delete-rate")
        assertEquals(ShareAnswer.Refused(Refusal.DeleteRate, 429), runBlocking { client.delete(receipt) })
        reply = refuse(503, "delete-full")
        assertEquals(ShareAnswer.Refused(Refusal.DeleteFull, 503), runBlocking { client.delete(receipt) })
        reply = { it.sendResponseHeaders(201, -1) }
        assertEquals(ShareAnswer.NoAnswer(201), runBlocking { client.delete(receipt) })
    }

    private fun upload() = runBlocking { client.upload(cleanJpeg(), "{}") }

    private fun multipart(seen: Seen): List<Pair<String, ByteArray>> {
        val boundary = checkNotNull(seen.header("Content-Type")).substringAfter("boundary=")
        val body = String(seen.body, Charsets.ISO_8859_1)
        assertTrue(body.endsWith("\r\n--$boundary--\r\n"))
        return body
            .removeSuffix("\r\n--$boundary--\r\n")
            .split("--$boundary\r\n")
            .drop(1)
            .map { part ->
                val (head, content) = part.split("\r\n\r\n", limit = 2)
                val name = Regex("name=\"([^\"]+)\"").find(head)!!.groupValues[1]
                name to content.removeSuffix("\r\n").toByteArray(Charsets.ISO_8859_1)
            }
    }
}
