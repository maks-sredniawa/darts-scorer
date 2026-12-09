package app.dartsscorer.ui.visit

import android.content.Context
import androidx.compose.runtime.Composable
import app.dartsscorer.camera.PairingStore
import app.dartsscorer.link.CameraLink
import app.dartsscorer.link.LinkIdentity
import app.dartsscorer.link.PlayerLink
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** The release half of `phase-H.md` §2's seam: the Player's phone, reading on itself, as before checkpoint B. */
@Suppress("UNUSED_PARAMETER")
fun visitLinks(
    context: Context,
    pairing: PairingStore,
    playerLink: PlayerLink,
    photos: DeviceVisitPhotos,
    identity: suspend () -> LinkIdentity,
    scope: CoroutineScope,
): VisitLinks =
    object : VisitLinks {
        override val link: CameraLink = playerLink
        override val pin: Flow<String?> = pairing.cameraPins.map { it.firstOrNull() }
        override val photos: VisitPhotos = photos
    }

fun visitArrived() = Unit

fun visitDrawn() = Unit

@Composable
fun DebugRemoteStatus() = Unit
