package app.dartsscorer.ui.roles

import androidx.camera.core.ExposureState
import androidx.camera.core.Preview
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.viewModelScope
import app.dartsscorer.camera.PairingKind
import app.dartsscorer.camera.PairingPayload
import app.dartsscorer.camera.PairingStore
import app.dartsscorer.camera.PhoneRole
import app.dartsscorer.camera.Rig
import app.dartsscorer.link.PlayerLinkState
import app.dartsscorer.link.RemotePairing
import app.dartsscorer.media.EncodedPhoto
import app.dartsscorer.ui.visit.HubView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** The Remote's pairing rules of `phase-H.md` §5 and ADR-0010 decision 5, with a Hub that is not there. */
@OptIn(ExperimentalCoroutinesApi::class)
class RemotePairingViewModelTest {
    @get:Rule val folder = TemporaryFolder()

    private val dispatcher = StandardTestDispatcher()
    private val stores = CoroutineScope(UnconfinedTestDispatcher(dispatcher.scheduler) + SupervisorJob())
    private val pairing by lazy {
        PairingStore(PreferenceDataStoreFactory.create(scope = stores) { folder.newFile("pairing.preferences_pb") })
    }
    private val fingerprint = "0123456789ABCDEF".repeat(4)
    private val hubCode =
        PairingPayload(PairingPayload.VERSION, fingerprint, "FEDCBA9876543210".repeat(2), PairingKind.REMOTE)
    private val cameraCode = hubCode.copy(kind = PairingKind.CAMERA)
    private var viewModel: RemotePairingViewModel? = null

    @Before fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() {
        viewModel?.viewModelScope?.cancel()
        stores.cancel()
        Dispatchers.resetMain()
    }

    private fun screen(body: suspend TestScope.() -> Unit) =
        runTest(dispatcher) {
            try {
                body()
            } finally {
                viewModel?.viewModelScope?.cancel()
            }
        }

    private fun TestScope.remote(hub: FakeHub = FakeHub()): RemotePairingViewModel =
        RemotePairingViewModel(pairing, hub, NoRig, log = {})
            .also { viewModel = it }
            .also { vm -> backgroundScope.launch { vm.state.collect {} } }
            .also { runCurrent() }

    @Test
    fun `a pasted hub code pairs, pins the hub and makes this phone a remote`() =
        screen {
            val hub = FakeHub()
            val vm = remote(hub)
            assertEquals(false, vm.state.value.paired)
            assertTrue(vm.pairWithCode(hubCode.encode()))
            runCurrent()
            assertEquals(listOf(fingerprint), hub.paired)
            assertEquals(fingerprint, pairing.hubPin.first())
            assertEquals(PhoneRole.REMOTE, pairing.role.first())
            assertEquals(true, vm.state.value.paired)
            assertEquals(1, vm.state.value.pairingSwaps)
            assertNull(vm.state.value.attempt)
        }

    @Test
    fun `a refusal says so and leaves the phone as it was`() =
        screen {
            val vm = remote(FakeHub(RemotePairing.REFUSED))
            vm.pairWithCode(hubCode.encode())
            runCurrent()
            assertEquals(PairAttempt.Refused, vm.state.value.attempt)
            assertNull(pairing.hubPin.first())
            assertEquals(PhoneRole.PLAYER, pairing.role.first())
        }

    @Test
    fun `an outdated answer names the phone to update`() =
        screen {
            val vm = remote(FakeHub(RemotePairing.OUTDATED, updateHere = true))
            vm.pairWithCode(hubCode.encode())
            runCurrent()
            assertEquals(PairAttempt.UpdateRemote, vm.state.value.attempt)
        }

    @Test
    fun `a camera's code is named, and anything else is not a pairing code`() =
        screen {
            val hub = FakeHub()
            val vm = remote(hub)
            assertFalse(vm.pairWithCode(cameraCode.encode()))
            runCurrent()
            assertEquals(PairAttempt.CameraCode, vm.state.value.attempt)
            assertFalse(vm.pairWithCode("hello"))
            runCurrent()
            assertEquals(PairAttempt.NotACode, vm.state.value.attempt)
            vm.codeChanged()
            runCurrent()
            assertNull(vm.state.value.attempt)
            assertTrue(hub.paired.isEmpty())
        }

    @Test
    fun `a scanned QR that is not a pairing code is ignored`() =
        screen {
            val vm = remote()
            vm.scanned("https://example.com")
            runCurrent()
            assertNull(vm.state.value.attempt)
        }

    @Test
    fun `a scan that pairs pairs once, however many frames carry the code`() =
        screen {
            val hub = FakeHub(hold = true)
            val vm = remote(hub)
            vm.startScanning()
            repeat(3) { vm.scanned(hubCode.encode()) }
            runCurrent()
            assertEquals(1, hub.paired.size)
            assertFalse(vm.state.value.scanning)
            assertEquals(PairAttempt.Pairing, vm.state.value.attempt)
        }

    @Test
    fun `unpairing forgets the hub and makes this phone the Player's phone again`() =
        screen {
            val vm = remote()
            vm.pairWithCode(hubCode.encode())
            runCurrent()
            vm.unpair()
            runCurrent()
            assertNull(pairing.hubPin.first())
            assertEquals(PhoneRole.PLAYER, pairing.role.first())
            assertEquals(false, vm.state.value.paired)
            assertEquals(2, vm.state.value.pairingSwaps)
        }

    private class FakeHub(
        private val outcome: RemotePairing = RemotePairing.PAIRED,
        private val updateHere: Boolean = false,
        private val hold: Boolean = false,
    ) : HubLink {
        val paired = mutableListOf<String>()
        override val state: StateFlow<PlayerLinkState> = MutableStateFlow(PlayerLinkState.LOOKING)
        override val hub: Flow<HubView> = flowOf(HubView())

        override suspend fun pair(payload: PairingPayload): RemotePairing {
            paired += payload.fingerprint
            if (hold) awaitCancellation()
            return outcome
        }

        override suspend fun run(pin: String) = awaitCancellation()

        override fun updateHere(): Boolean = updateHere
    }

    private object NoRig : Rig {
        override var onQrText: ((String) -> Unit)? = null
        override var onOpened: (() -> Unit)? = null

        override suspend fun bind(
            owner: LifecycleOwner,
            displayRotation: Int,
        ) = Unit

        override fun unbind() = Unit

        override fun rotate(displayRotation: Int) = false

        override fun lockOnRing() = Unit

        override fun hasFlash() = false

        override fun setFlash(on: Boolean) = Unit

        override fun exposure(): ExposureState? = null

        override fun setExposureIndex(index: Int) = Unit

        override fun showPreviewOn(surface: Preview.SurfaceProvider?) = Unit

        override fun previewAspect(): Float? = null

        override suspend fun capture(): EncodedPhoto = throw UnsupportedOperationException()

        override fun close() = Unit
    }
}
