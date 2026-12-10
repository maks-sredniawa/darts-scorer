package app.dartsscorer.link

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import java.io.IOException
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.atomic.AtomicBoolean
import javax.net.ssl.SSLSocket

/**
 * What follows the peer's `HELLO`, run on the connection's own scope; `vouch` marks the peer as known,
 * so it stops counting against [MAX_UNAUTHENTICATED].
 */
internal typealias OnHello = suspend CoroutineScope.(session: LinkSession, hello: Frame, vouch: () -> Unit) -> Unit

/**
 * The listening end of a link, the Mounted camera's and the Hub's alike (ADR-0009, decision 3;
 * ADR-0010, decision 3): a port the system picks, advertised by NSD, local peers only, a fresh TLS
 * context per connection taking any client certificate, and the handshake and the peer's `HELLO`
 * under one deadline, then the caller's [OnHello].
 */
internal class LinkListener(
    private val advertiser: LinkAdvertiser,
    private val acceptsLoopback: Boolean,
    private val peer: String,
) {
    /** Connections still before their `HELLO`, from a peer not yet known; past this many, refused. */
    private val strangers = Semaphore(MAX_UNAUTHENTICATED)

    suspend fun serve(
        me: LinkIdentity,
        answer: OnHello,
    ): Unit =
        coroutineScope {
            ServerSocket(0).useCancellably { server ->
                advertiser.start(server.localPort, me.fingerprint)
                Log.i(LINK_TAG, "Listening on port ${server.localPort} as ${me.fingerprint}")
                try {
                    while (true) {
                        val socket = server.accept()
                        if (!strangers.tryAcquire()) {
                            Log.w(
                                LINK_TAG,
                                "Refused ${socket.inetAddress.hostAddress}: $MAX_UNAUTHENTICATED still greeting",
                            )
                            socket.close()
                            continue
                        }
                        launch {
                            val vouched = AtomicBoolean(false)
                            val vouch = { if (vouched.compareAndSet(false, true)) strangers.release() }
                            try {
                                greet(me, socket, answer, vouch)
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                Log.w(LINK_TAG, "A connection failed: $e")
                            } finally {
                                vouch()
                            }
                        }
                    }
                } finally {
                    advertiser.stop()
                }
            }
        }

    private suspend fun greet(
        me: LinkIdentity,
        plain: Socket,
        answer: OnHello,
        vouch: () -> Unit,
    ) {
        val address = plain.inetAddress
        if (!isLocalPeer(address) && !(acceptsLoopback && address.isLoopbackAddress)) {
            Log.w(LINK_TAG, "Refused ${address.hostAddress}: not a local address")
            plain.close()
            return
        }
        val tls = linkTlsContext(me, trusts = { true })
        plain.useCancellably {
            val (session, hello) =
                try {
                    plain.within(GREETING_MILLIS) {
                        val socket =
                            tls.socketFactory.createSocket(plain, address.hostAddress, plain.port, true) as SSLSocket
                        socket.useClientMode = false
                        socket.needClientAuth = true
                        socket.soTimeout = CameraServer.READ_TIMEOUT_MILLIS
                        socket.startHandshake()
                        val session = LinkSession(socket)
                        session to session.read(MAX_HELLO_BYTES)
                    }
                } catch (e: IOException) {
                    Log.w(LINK_TAG, "Refused ${address.hostAddress}: no handshake and HELLO in time ($e)")
                    return@useCancellably
                }
            try {
                answer(session, hello, vouch)
            } catch (e: IOException) {
                Log.i(LINK_TAG, "The $peer dropped: $e")
            } finally {
                session.close()
            }
        }
    }

    companion object {
        /**
         * A few, so a stranger opening connections cannot hold every IO thread. It does not stop a
         * denial of service: a peer on the same Wi-Fi that keeps reopening them can still lock the
         * real phone out.
         */
        const val MAX_UNAUTHENTICATED = 4
    }
}
