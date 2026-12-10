package app.dartsscorer.link

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.ext.SdkExtensions
import android.util.Log
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.net.InetAddress
import kotlin.coroutines.resume
import kotlin.random.Random

const val LINK_TAG = "MountedCameraLink"
private const val TXT_VERSION = "v"
private const val TXT_FINGERPRINT = "fp"
private const val RESOLVE_TIMEOUT_MILLIS = 5_000L

/**
 * Below T extensions 7 the platform drops mDNS packets unless the app holds a `MulticastLock`
 * (ADR-0009, decision 2). The Android version alone does not tell: the extensions come through Play
 * system updates.
 */
fun multicastLockNeeded(): Boolean =
    Build.VERSION.SDK_INT < Build.VERSION_CODES.R ||
        SdkExtensions.getExtensionVersion(Build.VERSION_CODES.TIRAMISU) < 7

/**
 * Held while NSD runs, and only where [multicastLockNeeded]; [skip] is R2's debug switch. Counted, since
 * one finder looks for up to three cameras at once and the first to stop must not drop the others' lock.
 */
class MulticastHold(
    context: Context,
    private val skip: () -> Boolean,
) {
    private val wifi = context.applicationContext.getSystemService(WifiManager::class.java)
    private var lock: WifiManager.MulticastLock? = null
    private var holders = 0

    @Synchronized
    fun acquire() {
        holders++
        if (lock != null) return
        val needed = multicastLockNeeded()
        if (!needed || skip()) {
            Log.i(LINK_TAG, "MulticastLock not taken: needed=$needed, skipped by the debug switch=${skip()}")
            return
        }
        lock = wifi.createMulticastLock(LINK_TAG).apply { setReferenceCounted(false) }.also { it.acquire() }
        Log.i(LINK_TAG, "MulticastLock acquired")
    }

    @Synchronized
    fun release() {
        if (holders == 0) return
        holders--
        if (holders > 0) return
        val held = lock ?: return
        held.release()
        lock = null
        Log.i(LINK_TAG, "MulticastLock released")
    }
}

/**
 * The two services a phone may advertise, each with a type of its own, so a 0.5.0 Player's phone
 * browsing for cameras never finds a Hub (ADR-0010, decision 3), and the version its TXT record says.
 */
enum class LinkService(
    val type: String,
    val namePrefix: String,
    val version: Int,
) {
    CAMERA("_dartsscorer._tcp.", "camera-", CAMERA_LINK_VERSION),
    HUB("_dartshub._tcp.", "hub-", LINK_VERSION),
}

/** An advertisement: a random name, and only the version and a fingerprint prefix. */
class LinkAdvertiser(
    context: Context,
    private val lock: MulticastHold,
    private val kind: LinkService,
) {
    private val nsd = context.applicationContext.getSystemService(NsdManager::class.java)
    private var listener: NsdManager.RegistrationListener? = null

    @Synchronized
    fun start(
        port: Int,
        fingerprint: String,
    ) {
        stop()
        lock.acquire()
        val info =
            NsdServiceInfo().apply {
                serviceName = kind.namePrefix + Random.nextBytes(4).toHex().lowercase()
                serviceType = kind.type
                setPort(port)
                setAttribute(TXT_VERSION, kind.version.toString())
                setAttribute(TXT_FINGERPRINT, fingerprint.fingerprintPrefix())
            }
        val registration =
            object : NsdManager.RegistrationListener {
                override fun onServiceRegistered(service: NsdServiceInfo) {
                    Log.i(LINK_TAG, "Advertising ${service.serviceName} on port $port")
                }

                override fun onRegistrationFailed(
                    service: NsdServiceInfo,
                    errorCode: Int,
                ) {
                    Log.w(LINK_TAG, "Advertising failed: $errorCode")
                }

                override fun onServiceUnregistered(service: NsdServiceInfo) {
                    Log.i(LINK_TAG, "Stopped advertising")
                }

                override fun onUnregistrationFailed(
                    service: NsdServiceInfo,
                    errorCode: Int,
                ) = Unit
            }
        nsd.registerService(info, NsdManager.PROTOCOL_DNS_SD, registration)
        listener = registration
    }

    @Synchronized
    fun stop() {
        listener?.let { runCatching { nsd.unregisterService(it) } }
        listener = null
        lock.release()
    }
}

/** A peer NSD resolved: where to connect, through which network, and who it says it is. */
class FoundPeer(
    val name: String,
    val address: InetAddress,
    val port: Int,
    val network: Network?,
    val version: Int?,
    val fingerprintPrefix: String?,
)

/** The connecting phone's half of NSD: what is advertised now, and a resolve per attempt. */
class LinkFinder(
    context: Context,
    private val lock: MulticastHold,
    val kind: LinkService,
) {
    private val appContext = context.applicationContext
    private val nsd = appContext.getSystemService(NsdManager::class.java)
    private val resolving = Mutex()

    /** The peers advertised right now, by service name. */
    fun advertised(): Flow<Map<String, NsdServiceInfo>> =
        callbackFlow {
            val seen = linkedMapOf<String, NsdServiceInfo>()
            val discovery =
                object : NsdManager.DiscoveryListener {
                    override fun onDiscoveryStarted(serviceType: String) {
                        Log.i(LINK_TAG, "Looking for ${kind.type}")
                    }

                    override fun onServiceFound(service: NsdServiceInfo) {
                        synchronized(seen) {
                            seen[service.serviceName] = service
                            trySend(seen.toMap())
                        }
                    }

                    override fun onServiceLost(service: NsdServiceInfo) {
                        synchronized(seen) {
                            seen.remove(service.serviceName)
                            trySend(seen.toMap())
                        }
                    }

                    override fun onDiscoveryStopped(serviceType: String) = Unit

                    override fun onStartDiscoveryFailed(
                        serviceType: String,
                        errorCode: Int,
                    ) {
                        Log.w(LINK_TAG, "Looking for ${kind.type} failed: $errorCode")
                    }

                    override fun onStopDiscoveryFailed(
                        serviceType: String,
                        errorCode: Int,
                    ) = Unit
                }
            lock.acquire()
            trySend(emptyMap())
            nsd.discoverServices(kind.type, NsdManager.PROTOCOL_DNS_SD, discovery)
            awaitClose {
                runCatching { nsd.stopServiceDiscovery(discovery) }
                lock.release()
            }
        }

    /**
     * One resolve at a time, as `resolveService` allows before API 34; null when it fails or takes
     * longer than [RESOLVE_TIMEOUT_MILLIS], since a service that left the network may never answer.
     */
    suspend fun resolve(service: NsdServiceInfo): FoundPeer? =
        resolving.withLock {
            var listener: NsdManager.ResolveListener? = null
            val found =
                withTimeoutOrNull(RESOLVE_TIMEOUT_MILLIS) {
                    suspendCancellableCoroutine { continuation ->
                        val resolve =
                            object : NsdManager.ResolveListener {
                                override fun onResolveFailed(
                                    info: NsdServiceInfo,
                                    errorCode: Int,
                                ) {
                                    Log.w(LINK_TAG, "Resolving ${info.serviceName} failed: $errorCode")
                                    if (continuation.isActive) continuation.resume(null)
                                }

                                override fun onServiceResolved(info: NsdServiceInfo) {
                                    if (continuation.isActive) continuation.resume(info.toFound())
                                }
                            }
                        listener = resolve
                        @Suppress("DEPRECATION")
                        nsd.resolveService(service, resolve)
                    }
                }
            if (found == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                listener?.let { runCatching { nsd.stopServiceResolution(it) } }
            }
            found
        }

    private fun NsdServiceInfo.toFound(): FoundPeer? {
        @Suppress("DEPRECATION")
        val address = host ?: return null
        return FoundPeer(
            name = serviceName,
            address = address,
            port = port,
            network = wifiNetwork(),
            version = attributes[TXT_VERSION]?.let { String(it, Charsets.US_ASCII).toIntOrNull() },
            fingerprintPrefix = attributes[TXT_FINGERPRINT]?.let { String(it, Charsets.US_ASCII).uppercase() },
        )
    }

    /**
     * The Wi-Fi network the peer was found on, so the connection leaves by it rather than by the
     * default route, which may be mobile data or the emulator's `eth0` (phase-G.md §4).
     */
    private fun NsdServiceInfo.wifiNetwork(): Network? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) network?.let { return it }
        val connectivity = appContext.getSystemService(ConnectivityManager::class.java)
        @Suppress("DEPRECATION")
        return connectivity.allNetworks.firstOrNull { candidate ->
            connectivity.getNetworkCapabilities(candidate)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        }
    }
}
