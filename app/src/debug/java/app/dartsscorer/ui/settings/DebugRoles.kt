package app.dartsscorer.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PowerManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import app.dartsscorer.AppContainer
import app.dartsscorer.BuildConfig
import app.dartsscorer.MainApplication
import app.dartsscorer.R
import app.dartsscorer.camera.PairingCode
import app.dartsscorer.camera.PairingKind
import app.dartsscorer.camera.PairingPayload
import app.dartsscorer.camera.PhoneRole
import app.dartsscorer.link.CaptureFailed
import app.dartsscorer.link.CaptureFailure
import app.dartsscorer.link.Frame
import app.dartsscorer.link.HubReading
import app.dartsscorer.link.HubServer
import app.dartsscorer.link.HubWork
import app.dartsscorer.link.LinkDebug
import app.dartsscorer.link.PlayerLink
import app.dartsscorer.link.PlayerLinkState
import app.dartsscorer.link.RemotePairing
import app.dartsscorer.link.freshToken
import app.dartsscorer.link.toVisitPhoto
import app.dartsscorer.theme.Spacing
import app.dartsscorer.ui.camera.parseLinkTarget
import app.dartsscorer.ui.visit.DeviceVisitPhotos
import app.dartsscorer.ui.visit.RoleVisitLinks
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.IOException
import java.util.UUID

/** Checkpoint A's roles (`phase-H.md` §1, *The apparatus*): the switch, and each role's debug controls. */
@Composable
fun DebugRoles() {
    val context = LocalContext.current
    val container = remember(context) { (context.applicationContext as MainApplication).container }
    val links = container.visitLinks as? RoleVisitLinks ?: return
    val scope = rememberCoroutineScope()
    val role by links.role.collectAsState()
    Text(
        stringResource(R.string.debug_role),
        modifier = Modifier.padding(top = Spacing.base).semantics { heading() },
    )
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Spacing.tight),
        modifier = Modifier.selectableGroup(),
    ) {
        for ((choice, label) in ROLES) {
            FilterChip(
                selected = role == choice,
                onClick = { scope.launch { container.pairing.setRole(choice) } },
                label = { Text(stringResource(label)) },
            )
        }
    }
    when (role) {
        PhoneRole.HUB -> DebugHub(container)
        PhoneRole.REMOTE -> DebugRemote(links)
        else -> Unit
    }
}

private val ROLES =
    listOf(
        PhoneRole.PLAYER to R.string.debug_role_player,
        PhoneRole.HUB to R.string.debug_role_hub,
        PhoneRole.REMOTE to R.string.debug_role_remote,
    )

@Composable
private fun DebugHub(container: AppContainer) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val work = remember { DebugHubWork(context.applicationContext, container.playerLink, container.visitPhotos) }
    val server =
        remember {
            HubServer(
                context.applicationContext,
                container::linkIdentity,
                container.pairing,
                BuildConfig.VERSION_NAME,
                LinkDebug.ACCEPTS_LOOPBACK,
                { LinkDebug.skipMulticastLock.value },
                work,
            )
        }
    val view = LocalView.current
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose {
            view.keepScreenOn = false
            server.forgetToken()
        }
    }
    LaunchedEffect(server) { server.serve() }
    LaunchedEffect(server) {
        container.pairing.cameraPins
            .map { it.firstOrNull() }
            .distinctUntilChanged()
            .collectLatest { pin -> if (pin != null) container.playerLink.run(pin) }
    }
    LaunchedEffect(server) {
        container.pairing.cameraPins.collect {
            work.camerasPaired = it.size
            work.camera = it.firstOrNull()
            server.statusChanged()
        }
    }
    LaunchedEffect(server) { container.playerLink.state.collect { server.statusChanged() } }
    var token by remember { mutableStateOf(freshToken()) }
    LaunchedEffect(token) { server.expectRemote(token) }
    val fingerprint by produceState<String?>(null) { value = container.linkIdentity().fingerprint }
    val code = fingerprint?.let { PairingPayload(PairingPayload.VERSION, it, token, PairingKind.REMOTE).encode() }
    val remotes by container.pairing.remotePins.collectAsState(emptyList())
    val connected by server.remoteConnected.collectAsState()
    val cameraPins by container.pairing.cameraPins.collectAsState(emptySet())
    val cameraState by container.playerLink.state.collectAsState()
    val none = stringResource(R.string.debug_none)
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.tight)) {
        Text(stringResource(R.string.debug_hub_serving))
        Text(
            stringResource(
                R.string.debug_hub_remote,
                remotes.firstOrNull()?.take(16) ?: none,
                connected.toString(),
            ),
        )
        Text(stringResource(R.string.debug_hub_camera, cameraPins.firstOrNull()?.take(16) ?: none, cameraState.name))
        SelectionContainer { Text(stringResource(R.string.debug_hub_code, code ?: "")) }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.tight)) {
            OutlinedButton(onClick = { code?.let { copy(context, it) } }) { Text(stringResource(R.string.debug_copy)) }
            OutlinedButton(onClick = { token = freshToken() }) { Text(stringResource(R.string.debug_new_code)) }
            OutlinedButton(
                onClick = {
                    scope.launch {
                        container.pairing.unpairRemotes()
                        server.dropRemotes()
                    }
                },
            ) { Text(stringResource(R.string.debug_unpair_remote)) }
        }
    }
}

private fun copy(
    context: Context,
    text: String,
) {
    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("code", text))
}

@Composable
private fun DebugRemote(links: RoleVisitLinks) {
    val scope = rememberCoroutineScope()
    var text by rememberSaveable { mutableStateOf("") }
    var result by remember { mutableStateOf<String?>(null) }
    val hubPin by links.pairing.hubPin.collectAsState(null)
    val target by LinkDebug.hubTarget.collectAsState()
    var address by rememberSaveable { mutableStateOf(target?.let { "${it.hostString}:${it.port}" } ?: "") }
    val pairing = stringResource(R.string.debug_remote_pairing)
    val notACode = stringResource(R.string.debug_remote_not_a_code)
    val cameraCode = stringResource(R.string.debug_remote_camera_code)
    val none = stringResource(R.string.debug_none)
    val refused = result in setOf(notACode, cameraCode, RemotePairing.REFUSED.name)
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.tight)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(Spacing.tight),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text(stringResource(R.string.debug_remote_code)) },
                isError = refused,
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            OutlinedButton(
                onClick = {
                    when (val code = PairingPayload.read(text, PairingKind.REMOTE)) {
                        PairingCode.Invalid -> result = notACode
                        is PairingCode.OtherKind -> result = cameraCode
                        is PairingCode.Valid ->
                            scope.launch {
                                result = pairing
                                val outcome = withTimeoutOrNull(PAIRING_MILLIS) { links.remote.pair(code.payload) }
                                if (outcome == RemotePairing.PAIRED) links.pairing.pinHub(code.payload.fingerprint)
                                result = (outcome ?: RemotePairing.UNREACHABLE).name
                            }
                    }
                },
            ) { Text(stringResource(R.string.debug_pair)) }
        }
        result?.let {
            Text(
                stringResource(R.string.debug_remote_pairing_result, it),
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        Text(stringResource(R.string.debug_remote_hub, hubPin?.take(16) ?: none))
        OutlinedButton(onClick = { scope.launch { links.pairing.unpairHub() } }) {
            Text(stringResource(R.string.debug_unpair_hub))
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(Spacing.tight),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = address,
                onValueChange = { address = it },
                label = { Text(stringResource(R.string.debug_hub_address)) },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            OutlinedButton(
                onClick = {
                    scope.launch {
                        LinkDebug.hubTarget.value =
                            withContext(
                                Dispatchers.IO,
                            ) { parseLinkTarget(address) }
                    }
                },
            ) { Text(stringResource(R.string.debug_link_address_use)) }
        }
    }
}

private const val PAIRING_MILLIS = 60_000L

/**
 * What a Hub does for its Remote in checkpoint A: the Player's phone's camera link and its reading,
 * on a JPEG held in `cacheDir/hub/` only while it is read. Storing the Visit is checkpoint C's.
 */
private class DebugHubWork(
    private val context: Context,
    private val playerLink: PlayerLink,
    private val photos: DeviceVisitPhotos,
) : HubWork {
    @Volatile var camerasPaired = 0

    @Volatile var camera: String? = null

    @Volatile private var readMillis = 0

    override suspend fun take(): HubReading {
        val received = playerLink.capture()
        return readJpeg(received.jpeg, camera, display = true)
    }

    override suspend fun read(jpeg: ByteArray): HubReading = readJpeg(jpeg, null, display = false)

    private suspend fun readJpeg(
        jpeg: ByteArray,
        camera: String?,
        display: Boolean,
    ): HubReading {
        val file = File(File(context.cacheDir, "hub").apply { mkdirs() }, "${UUID.randomUUID()}.jpg")
        try {
            withContext(Dispatchers.IO) { file.writeBytes(jpeg) }
            val started = System.nanoTime()
            val read = photos.readFile(file) ?: throw CaptureFailed(CaptureFailure.CAMERA_ERROR)
            readMillis = ((System.nanoTime() - started) / 1_000_000).toInt()
            return HubReading(
                read.located.toVisitPhoto(camera, read.width, read.height, if (display) jpeg else null),
                readMillis,
            )
        } catch (e: IOException) {
            throw CaptureFailed(CaptureFailure.CAMERA_ERROR)
        } finally {
            withContext(NonCancellable + Dispatchers.IO) { file.delete() }
        }
    }

    override fun status(): Frame.Status =
        Frame.Status(
            camerasPaired,
            if (playerLink.state.value == PlayerLinkState.CONNECTED) 1 else 0,
            reading = false,
            thermal(),
            readMillis,
        )

    private fun thermal(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            context.getSystemService(PowerManager::class.java).currentThermalStatus
        } else {
            -1
        }
}
