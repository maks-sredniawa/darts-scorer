package app.dartsscorer.link

import android.net.Network
import android.net.nsd.NsdServiceInfo
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.ConnectException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket

/**
 * Android throws [ConnectException] for every connect errno but a timeout, EHOSTUNREACH and
 * EADDRNOTAVAIL: a refusal, and also ENETUNREACH or EPERM. Those are not retried on another route;
 * a timeout, no route to the host, or a socket that could not be bound to the network is.
 */
internal fun anotherRouteMayWork(failure: IOException): Boolean = failure !is ConnectException

/** Where to connect: what NSD resolved, or the debug build's address field. */
class LinkTarget(
    val label: String,
    val address: InetAddress,
    val port: Int,
    val network: Network?,
    val fingerprintPrefix: String?,
)

internal class Opened(
    val session: LinkSession,
    val reply: Frame,
)

/**
 * The connecting end of a link, the Player's phone's to its camera and the Remote's to its Hub alike:
 * the peers NSD found or the debug address, the local-peer check, and a connection through the Wi-Fi
 * network with the default route as the fallback (`phase-G.md` §4).
 */
internal class LinkDialer(
    private val finder: LinkFinder,
    private val debugTarget: StateFlow<InetSocketAddress?>,
    private val acceptsLoopback: Boolean,
) {
    private val peer = finder.kind.namePrefix.removeSuffix("-")

    fun advertised(): Flow<Map<String, NsdServiceInfo>> = finder.advertised()

    /**
     * The debug address first, then what NSD found: with several cameras, one may sit behind an
     * `adb forward` while the others are found on the shared Wi-Fi (`phase-H.md` §7).
     */
    suspend fun targets(advertised: Map<String, NsdServiceInfo>): List<LinkTarget> {
        val debug =
            debugTarget.value?.let { address ->
                LinkTarget("debug ${address.hostString}:${address.port}", address.address, address.port, null, null)
            }
        return listOfNotNull(debug) + found(advertised)
    }

    private suspend fun found(advertised: Map<String, NsdServiceInfo>): List<LinkTarget> =
        advertised.values.mapNotNull { service ->
            val found = finder.resolve(service) ?: return@mapNotNull null
            if (found.version != null && found.version != finder.kind.version) {
                Log.w(LINK_TAG, "The $peer ${found.name} advertises link version ${found.version}")
            }
            if (!allowed(found.address)) {
                Log.w(LINK_TAG, "The $peer ${found.name} resolved to ${found.address.hostAddress}: not a local address")
                return@mapNotNull null
            }
            LinkTarget(found.name, found.address, found.port, found.network, found.fingerprintPrefix)
        }

    fun allowed(address: InetAddress) = isLocalPeer(address) || (acceptsLoopback && address.isLoopbackAddress)

    /**
     * The handshake and the peer's first frame share one deadline, and that frame is read under
     * [MAX_HELLO_BYTES], since nothing about the peer is known yet.
     */
    suspend fun open(
        target: LinkTarget,
        tls: SSLContext,
        hello: Frame.Hello,
    ): Opened =
        withContext(Dispatchers.IO) {
            if (!allowed(target.address)) throw IOException("${target.address.hostAddress} is not a local address")
            val plain = connected(target)
            try {
                plain.within(GREETING_MILLIS) {
                    val socket =
                        tls.socketFactory.createSocket(
                            plain,
                            target.address.hostAddress,
                            target.port,
                            true,
                        ) as SSLSocket
                    socket.soTimeout = CameraServer.READ_TIMEOUT_MILLIS
                    socket.startHandshake()
                    val session = LinkSession(socket)
                    session.send(hello)
                    Opened(session, session.read(MAX_HELLO_BYTES))
                }
            } catch (e: Throwable) {
                plain.close()
                throw e
            }
        }

    /**
     * Through the network NSD found the peer on, else by whatever route the system picks: an app
     * under a VPN it cannot bypass may not bind to Wi-Fi at all (`EPERM`), and a phone hosting the
     * hotspot has no Wi-Fi network of its own to bind to. [allowed] still holds for either.
     */
    private fun connected(target: LinkTarget): Socket {
        val address = InetSocketAddress(target.address, target.port)
        target.network?.let { network ->
            var bound: Socket? = null
            try {
                bound = network.socketFactory.createSocket()
                bound.connect(address, CONNECT_TIMEOUT_MILLIS)
                return bound
            } catch (e: IOException) {
                bound?.close()
                if (!anotherRouteMayWork(e)) throw e
                Log.i(
                    LINK_TAG,
                    "The $peer ${target.label} not reachable through network $network, trying the default route: $e",
                )
            }
        }
        val plain = Socket()
        try {
            plain.connect(address, CONNECT_TIMEOUT_MILLIS)
        } catch (e: IOException) {
            plain.close()
            throw e
        }
        return plain
    }

    private companion object {
        const val CONNECT_TIMEOUT_MILLIS = 5_000
    }
}
