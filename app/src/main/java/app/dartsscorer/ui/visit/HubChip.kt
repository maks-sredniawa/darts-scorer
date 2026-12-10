package app.dartsscorer.ui.visit

import app.dartsscorer.link.PlayerLinkState

/** What a Remote knows of its Hub from the Hub's `STATUS` and the link's version rule (ADR-0010, decisions 3 and 6). */
data class HubView(
    /** Null until the first `STATUS` of this connection. */
    val camerasPaired: Int? = null,
    val camerasConnected: Int = 0,
    /** On *Outdated*: true when this phone is the one to update. */
    val updateThis: Boolean = false,
)

/** The Remote's chip on the Visit screen (`phase-H.md` §5, *The remote's Visit screen*). */
sealed interface HubChip {
    data object Looking : HubChip

    data class Cameras(
        val connected: Int,
        val paired: Int,
    ) : HubChip

    data object NoCamera : HubChip

    data object NotFound : HubChip

    data object PairAgain : HubChip

    data object UpdateHub : HubChip

    data object UpdateRemote : HubChip
}

fun hubChip(
    link: PlayerLinkState,
    hub: HubView,
): HubChip =
    when (link) {
        PlayerLinkState.LOOKING -> HubChip.Looking
        PlayerLinkState.CONNECTED ->
            when (val paired = hub.camerasPaired) {
                null -> HubChip.Looking
                0 -> HubChip.NoCamera
                else -> HubChip.Cameras(hub.camerasConnected, paired)
            }
        PlayerLinkState.NOT_FOUND -> HubChip.NotFound
        PlayerLinkState.PAIR_AGAIN -> HubChip.PairAgain
        PlayerLinkState.OUTDATED -> if (hub.updateThis) HubChip.UpdateRemote else HubChip.UpdateHub
    }

/**
 * Whether *Take with the mounted camera* is the main button. On the Player's phone, always; on a
 * Remote, while it looks for its Hub and once the Hub has a camera, but not while the Hub cannot be
 * reached: then *Take a Photo* is main, read on this phone, decided at the tap (ADR-0010, decision 9).
 */
fun takesWithCamera(
    link: PlayerLinkState,
    hub: HubView?,
): Boolean =
    when {
        hub == null -> true
        link == PlayerLinkState.LOOKING -> true
        link == PlayerLinkState.CONNECTED -> hub.camerasPaired.let { it == null || it > 0 }
        else -> false
    }
