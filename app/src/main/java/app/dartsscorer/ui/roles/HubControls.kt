package app.dartsscorer.ui.roles

/** The Hub screen's controls that can hold focus, so the dim can hand it back (`phase-H.md` §5). */
sealed interface HubControl {
    data object Heading : HubControl

    data object RemoteHeading : HubControl

    data object UnpairRemote : HubControl

    data class MainCamera(
        val number: Int,
    ) : HubControl

    data class UnpairCamera(
        val number: Int,
    ) : HubControl

    data object AddCamera : HubControl

    data object Stop : HubControl

    data object Settings : HubControl
}

fun presentControls(state: HubUiState): Set<HubControl> =
    buildSet {
        add(HubControl.Heading)
        if (state.remotePaired != null) add(HubControl.RemoteHeading)
        if (state.remotePaired == true) add(HubControl.UnpairRemote)
        state.cameras.forEach {
            if (state.cameras.size > 1) add(HubControl.MainCamera(it.number))
            add(HubControl.UnpairCamera(it.number))
        }
        if (state.canAddCamera) add(HubControl.AddCamera)
        add(HubControl.Stop)
        add(HubControl.Settings)
    }

fun focusAfterWake(
    held: HubControl,
    present: Set<HubControl>,
): HubControl = if (held in present) held else HubControl.Heading
