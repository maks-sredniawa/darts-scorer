package app.dartsscorer.link

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket

/** A socket closed to wake a cancelled read ends as a cancellation. Fails toward the "Stop being a camera" crash. */
class LinkCancellationTest {
    @Test
    fun `a blocked accept cancelled ends as a cancellation, not a socket failure`() =
        runBlocking {
            val ended = CompletableDeferred<Throwable>()
            val job =
                launch(Dispatchers.IO) {
                    try {
                        ServerSocket(0, 1, InetAddress.getLoopbackAddress()).useCancellably { it.accept() }
                    } catch (e: Throwable) {
                        ended.complete(e)
                        throw e
                    }
                }
            delay(200)
            job.cancel()
            job.join()
            val failure = ended.await()
            assertTrue("ended with $failure", failure is CancellationException)
        }

    @Test
    fun `a blocked read cancelled within its deadline ends as a cancellation`() =
        runBlocking {
            ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { server ->
                val socket = Socket(server.inetAddress, server.localPort)
                val ended = CompletableDeferred<Throwable>()
                val job =
                    launch(Dispatchers.IO) {
                        try {
                            socket.useCancellably { it.within(60_000) { it.getInputStream().read() } }
                        } catch (e: Throwable) {
                            ended.complete(e)
                            throw e
                        }
                    }
                delay(200)
                job.cancel()
                job.join()
                val failure = ended.await()
                assertTrue("ended with $failure", failure is CancellationException)
            }
        }
}
