package app.dartsscorer.ui.camera

import androidx.camera.core.ExposureState
import androidx.camera.core.Preview
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.viewModelScope
import app.dartsscorer.camera.CameraLight
import app.dartsscorer.camera.DimTimer
import app.dartsscorer.camera.PairingPayload
import app.dartsscorer.camera.PairingStore
import app.dartsscorer.camera.PhoneRole
import app.dartsscorer.camera.Rig
import app.dartsscorer.data.AppPreferences
import app.dartsscorer.link.CameraLinkState
import app.dartsscorer.link.CameraListener
import app.dartsscorer.media.EncodedPhoto
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** The dimming, pairing and light rules of `phase-G.md` §3, on a virtual clock and a camera that is not there. */
@OptIn(ExperimentalCoroutinesApi::class)
class CameraRoleViewModelTest {
    @get:Rule val folder = TemporaryFolder()

    private val dispatcher = StandardTestDispatcher()
    private val stores = CoroutineScope(UnconfinedTestDispatcher(dispatcher.scheduler) + SupervisorJob())
    private val preferences by lazy {
        AppPreferences(PreferenceDataStoreFactory.create(scope = stores) { folder.newFile("app.preferences_pb") })
    }
    private val pairing by lazy {
        PairingStore(PreferenceDataStoreFactory.create(scope = stores) { folder.newFile("pairing.preferences_pb") })
    }
    private val code =
        PairingPayload(PairingPayload.VERSION, "0123456789ABCDEF".repeat(4), "FEDCBA9876543210".repeat(2))
    private var viewModel: CameraRoleViewModel? = null

    @Before fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() {
        viewModel?.viewModelScope?.cancel()
        stores.cancel()
        Dispatchers.resetMain()
    }

    /** Ends the ViewModel's own scope with the test, or `runTest` would follow the dimmed line's moves forever. */
    private fun screen(body: suspend TestScope.() -> Unit) =
        runTest(dispatcher) {
            try {
                body()
            } finally {
                viewModel?.viewModelScope?.cancel()
            }
        }

    private fun TestScope.camera(rig: Rig = FakeRig()): CameraRoleViewModel =
        CameraRoleViewModel(pairing, preferences, rig, NoLink, clock = { testScheduler.currentTime }, log = {})
            .also { viewModel = it }
            .also { vm -> backgroundScope.launch { vm.state.collect {} } }
            .also { runCurrent() }

    private fun TestScope.pairWithCode(vm: CameraRoleViewModel) {
        assertTrue(vm.pairWithCode(code.encode()))
        runCurrent()
    }

    private fun TestScope.idle(millis: Long = DimTimer.IDLE_MILLIS + 1) {
        advanceTimeBy(millis)
        runCurrent()
    }

    @Test
    fun `a capture while paired dims the screen after the idle time`() =
        screen {
            val vm = camera()
            pairWithCode(vm)
            vm.capture()
            idle()
            assertTrue(vm.state.value.dimmed)
        }

    @Test
    fun `pairing from a focused field still arms the dim once the field is gone`() =
        screen {
            val vm = camera()
            vm.inputActive(true)
            pairWithCode(vm)
            vm.inputActive(false)
            vm.capture()
            idle()
            assertTrue(vm.state.value.dimmed)
        }

    @Test
    fun `leaving the camera role makes the phone the Player's phone again`() =
        screen {
            val vm = camera()
            assertEquals(PhoneRole.MOUNTED_CAMERA, pairing.role.first())
            vm.stop()
            assertEquals(PhoneRole.PLAYER, pairing.role.first())
        }

    @Test
    fun `a Remote that leaves the camera role is still a Remote`() =
        screen {
            pairing.pinHub("0123456789ABCDEF".repeat(4))
            pairing.setRole(PhoneRole.REMOTE)
            val vm = camera()
            assertEquals(PhoneRole.MOUNTED_CAMERA, pairing.role.first())
            vm.stop()
            assertEquals(PhoneRole.REMOTE, pairing.role.first())
        }

    @Test
    fun `unpairing disarms the dim`() =
        screen {
            val vm = camera()
            pairWithCode(vm)
            vm.capture()
            vm.unpair()
            runCurrent()
            idle(DimTimer.IDLE_MILLIS * 3)
            assertFalse(vm.state.value.dimmed)
            assertEquals(false, vm.state.value.paired)
        }

    @Test
    fun `an open confirmation holds the screen lit`() =
        screen {
            val vm = camera()
            pairWithCode(vm)
            vm.capture()
            vm.inputActive(true)
            idle(DimTimer.IDLE_MILLIS * 3)
            assertFalse(vm.state.value.dimmed)
            vm.inputActive(false)
            idle()
            assertTrue(vm.state.value.dimmed)
        }

    @Test
    fun `each pairing change is counted, the first read of the store is not`() =
        screen {
            val vm = camera()
            assertEquals(false, vm.state.value.paired)
            assertEquals(0, vm.state.value.pairingSwaps)
            pairWithCode(vm)
            assertEquals(true, vm.state.value.paired)
            assertEquals(1, vm.state.value.pairingSwaps)
            vm.unpair()
            runCurrent()
            assertEquals(false, vm.state.value.paired)
            assertEquals(2, vm.state.value.pairingSwaps)
        }

    @Test
    fun `a camera opened already paired starts with no change to announce`() =
        screen {
            pairing.pinPlayer(code)
            val vm = camera()
            assertEquals(true, vm.state.value.paired)
            assertEquals(0, vm.state.value.pairingSwaps)
        }

    @Test
    fun `the flash switch shows only once a camera with a flash is bound`() =
        screen {
            val vm = camera(FakeRig(flash = true))
            pairWithCode(vm)
            assertFalse(vm.state.value.hasFlash)
            vm.bind(NoOwner, 0)
            runCurrent()
            assertTrue(vm.state.value.hasFlash)
        }

    @Test
    fun `a camera without a flash never shows the switch`() =
        screen {
            val vm = camera(FakeRig(flash = false))
            pairWithCode(vm)
            vm.bind(NoOwner, 0)
            runCurrent()
            assertFalse(vm.state.value.hasFlash)
        }

    @Test
    fun `the flash is off until the switch is turned on, and the choice is stored`() =
        screen {
            val rig = FakeRig(flash = true)
            val vm = camera(rig)
            assertEquals(CameraLight.OFF, vm.state.value.light)
            assertFalse(rig.flashOn)
            vm.setLight(CameraLight.EACH_PHOTO)
            runCurrent()
            assertEquals(CameraLight.EACH_PHOTO, vm.state.value.light)
            assertTrue(rig.flashOn)
            assertEquals(CameraLight.EACH_PHOTO, pairing.cameraLight.first())
        }

    @Test
    fun `a stored flash choice reaches the camera when the screen opens`() =
        screen {
            pairing.setCameraLight(CameraLight.EACH_PHOTO)
            val rig = FakeRig(flash = true)
            camera(rig)
            assertTrue(rig.flashOn)
        }

    @Test
    fun `focus and exposure lock on the ring each time the camera opens, after each capture and on a turn`() =
        screen {
            val rig = FakeRig()
            val vm = camera(rig)
            vm.bind(NoOwner, 0)
            runCurrent()
            assertEquals(1, rig.locks)
            vm.capture()
            assertEquals(2, rig.locks)
            vm.rotated(0)
            assertEquals(2, rig.locks)
            vm.rotated(2)
            assertEquals(3, rig.locks)
            rig.stopAndStart()
            assertEquals(4, rig.locks)
        }

    @Test
    fun `the chosen exposure is set again when the camera opens after a stop`() =
        screen {
            val rig = FakeRig()
            val vm = camera(rig)
            vm.bind(NoOwner, 0)
            runCurrent()
            assertEquals(emptyList<Int>(), rig.exposures)
            vm.setExposureIndex(2)
            runCurrent()
            assertEquals(2, vm.state.value.exposureIndex)
            rig.stopAndStart()
            assertEquals(listOf(2, 2), rig.exposures)
            assertEquals(2, vm.state.value.exposureIndex)
        }

    @Test
    fun `a failed capture still locks on the ring again`() =
        screen {
            val rig = FakeRig(failCapture = true)
            val vm = camera(rig)
            assertTrue(runCatching { vm.capture() }.isFailure)
            assertEquals(1, rig.locks)
        }

    private class FakeRig(
        private val flash: Boolean = false,
        private val failCapture: Boolean = false,
    ) : Rig {
        var locks = 0
        var flashOn = false
        val exposures = mutableListOf<Int>()
        private var rotation = 0

        override var onQrText: ((String) -> Unit)? = null
        override var onOpened: (() -> Unit)? = null

        override suspend fun bind(
            owner: LifecycleOwner,
            displayRotation: Int,
        ) {
            rotation = displayRotation
            onOpened?.invoke()
        }

        fun stopAndStart() {
            onOpened?.invoke()
        }

        override fun unbind() = Unit

        override fun rotate(displayRotation: Int): Boolean {
            if (displayRotation == rotation) return false
            rotation = displayRotation
            return true
        }

        override fun lockOnRing() {
            locks++
        }

        override fun hasFlash() = flash

        override fun setFlash(on: Boolean) {
            flashOn = on
        }

        override fun exposure(): ExposureState? = null

        override fun setExposureIndex(index: Int) {
            exposures += index
        }

        override fun showPreviewOn(surface: Preview.SurfaceProvider?) = Unit

        override fun previewAspect(): Float? = null

        override suspend fun capture(): EncodedPhoto {
            if (failCapture) throw IllegalStateException("The camera is not bound")
            return EncodedPhoto(ByteArray(0), 1, 1)
        }

        override fun close() = Unit
    }

    private object NoOwner : LifecycleOwner {
        override val lifecycle: Lifecycle get() = error("The fake camera binds to nothing")
    }

    private object NoLink : CameraListener {
        override val state = MutableStateFlow(CameraLinkState.WAITING)

        override fun expectPairing(payload: PairingPayload) = Unit

        override fun forget() = Unit

        override suspend fun serve(capture: suspend () -> EncodedPhoto) = Unit
    }
}
