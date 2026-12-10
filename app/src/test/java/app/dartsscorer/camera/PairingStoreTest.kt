package app.dartsscorer.camera

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * `phase-G.md`, *Tests*: the store is under `noBackupFilesDir`, never under `filesDir`, whose
 * `datastore/` both backup rule files include whole. Fails toward a restored phone coming back in the
 * camera role with stale pins. `phase-H.md`, *Tests*: the camera list and the main camera fail toward
 * the main camera changing silently.
 */
class PairingStoreTest {
    @get:Rule val folder = TemporaryFolder()

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val dataStore by lazy {
        PreferenceDataStoreFactory.create(scope = scope) { folder.newFile("pairing.preferences_pb") }
    }
    private val store by lazy { PairingStore(dataStore) }

    @After fun tearDown() = scope.cancel()

    @Test
    fun `the store file is under noBackupFilesDir and outside the backed-up datastore folder`() {
        val app = File("/data/user/0/com.maksforge.dartsscorer")
        val noBackup = File(app, "no_backup")
        val filesDir = File(app, "files")
        val file = pairingStoreFile(noBackup)
        assertEquals(noBackup, file.parentFile)
        assertFalse(file.path.startsWith(filesDir.path + File.separator))
    }

    @Test
    fun `the role is stored by enum name and defaults to the Player's phone`() =
        runBlocking {
            assertEquals(PhoneRole.PLAYER, store.role.first())
            store.setRole(PhoneRole.MOUNTED_CAMERA)
            assertEquals(PhoneRole.MOUNTED_CAMERA, store.role.first())
            assertEquals("MOUNTED_CAMERA", dataStore.data.first()[PairingStore.Keys.ROLE])
        }

    @Test
    fun `an unknown stored role reads as the Player's phone`() =
        runBlocking {
            dataStore.edit { it[PairingStore.Keys.ROLE] = "SOMETHING_LATER" }
            assertEquals(PhoneRole.PLAYER, store.role.first())
        }

    @Test
    fun `a pin is the payload's fingerprint, and unpairing clears it`() =
        runBlocking {
            val payload = PairingPayload(PairingPayload.VERSION, "AB".repeat(32), "CD".repeat(16))
            assertNull(store.playerPin.first())
            store.pinPlayer(payload)
            assertEquals(payload.fingerprint, store.playerPin.first())
            store.unpairPlayer()
            assertNull(store.playerPin.first())
        }

    @Test
    fun `the camera's light is stored by enum name and defaults to off`() =
        runBlocking {
            assertEquals(CameraLight.OFF, store.cameraLight.first())
            store.setCameraLight(CameraLight.EACH_PHOTO)
            assertEquals(CameraLight.EACH_PHOTO, store.cameraLight.first())
            assertEquals("EACH_PHOTO", dataStore.data.first()[PairingStore.Keys.CAMERA_LIGHT])
        }

    @Test
    fun `an unknown stored light reads as off`() =
        runBlocking {
            dataStore.edit { it[PairingStore.Keys.CAMERA_LIGHT] = "TORCH" }
            assertEquals(CameraLight.OFF, store.cameraLight.first())
        }

    @Test
    fun `the camera ask is remembered`() =
        runBlocking {
            assertFalse(store.cameraAsked.first())
            store.markCameraAsked()
            assertTrue(store.cameraAsked.first())
        }

    @Test
    fun `the Player's phone pins cameras, and unpairing them all clears the pins, the list and the main camera`() =
        runBlocking {
            assertEquals(emptySet<String>(), store.cameraPins.first())
            store.pinCamera("AB".repeat(32))
            assertEquals(setOf("AB".repeat(32)), store.cameraPins.first())
            store.unpairCameras()
            assertEquals(emptySet<String>(), store.cameraPins.first())
            assertEquals(PairedCameras(), store.cameras.first())
            assertNull(dataStore.data.first()[PairingStore.Keys.MAIN_CAMERA])
        }

    @Test
    fun `a Hub keeps one Remote as a one-element JSON list, and pairing another replaces it`() =
        runBlocking {
            assertEquals(emptyList<String>(), store.remotePins.first())
            store.pinRemote("AB".repeat(32))
            store.pinRemote("CD".repeat(32))
            assertEquals(listOf("CD".repeat(32)), store.remotePins.first())
            assertEquals("[\"${"CD".repeat(32)}\"]", dataStore.data.first()[PairingStore.Keys.REMOTE_PINS])
            store.unpairRemotes()
            assertEquals(emptyList<String>(), store.remotePins.first())
        }

    @Test
    fun `a Remote pins its Hub, and unpairing clears it`() =
        runBlocking {
            assertNull(store.hubPin.first())
            store.pinHub("EF".repeat(32))
            assertEquals("EF".repeat(32), store.hubPin.first())
            store.unpairHub()
            assertNull(store.hubPin.first())
        }

    @Test
    fun `the Hub and Remote roles are stored by name in the no-backup store`() =
        runBlocking {
            store.setRole(PhoneRole.HUB)
            assertEquals("HUB", dataStore.data.first()[PairingStore.Keys.ROLE])
            store.setRole(PhoneRole.REMOTE)
            assertEquals(PhoneRole.REMOTE, store.role.first())
        }

    private val one = "A1".repeat(32)
    private val two = "B2".repeat(32)
    private val three = "C3".repeat(32)

    @Test
    fun `cameras are numbered by pairing order and the first is main until one is chosen`() =
        runBlocking {
            assertTrue(store.pinCamera(two))
            assertTrue(store.pinCamera(one))
            val cameras = store.cameras.first()
            assertEquals(listOf(two, one), cameras.order)
            assertEquals(two, cameras.mainCamera)
            assertEquals("[\"$two\",\"$one\"]", dataStore.data.first()[PairingStore.Keys.CAMERA_ORDER])
        }

    @Test
    fun `choosing a main camera renumbers none`() =
        runBlocking {
            listOf(one, two, three).forEach { store.pinCamera(it) }
            store.setMainCamera(three)
            val cameras = store.cameras.first()
            assertEquals(listOf(one, two, three), cameras.order)
            assertEquals(three, cameras.mainCamera)
            assertEquals(3, cameras.numberOf(three))
        }

    @Test
    fun `unpairing a camera that is not main leaves the main camera where it was`() =
        runBlocking {
            listOf(one, two, three).forEach { store.pinCamera(it) }
            store.setMainCamera(three)
            store.unpairCamera(one)
            val cameras = store.cameras.first()
            assertEquals(listOf(two, three), cameras.order)
            assertEquals(three, cameras.mainCamera)
            assertEquals(setOf(two, three), store.cameraPins.first())
        }

    @Test
    fun `unpairing the main camera and pairing the same phone again leaves it last and not main`() =
        runBlocking {
            listOf(one, two, three).forEach { store.pinCamera(it) }
            store.setMainCamera(two)
            store.unpairCamera(two)
            assertNull(dataStore.data.first()[PairingStore.Keys.MAIN_CAMERA])
            assertEquals(one, store.cameras.first().mainCamera)
            store.pinCamera(two)
            val cameras = store.cameras.first()
            assertEquals(listOf(one, three, two), cameras.order)
            assertEquals(one, cameras.mainCamera)
        }

    @Test
    fun `a fourth camera is refused and nothing of it is stored`() =
        runBlocking {
            listOf(one, two, three).forEach { assertTrue(store.pinCamera(it)) }
            assertFalse(store.pinCamera("D4".repeat(32)))
            assertEquals(setOf(one, two, three), store.cameraPins.first())
            assertTrue(store.cameras.first().full)
        }

    @Test
    fun `a phone updated from phase G gets its one camera as Camera 1 and main, without a new pairing`() =
        runBlocking {
            dataStore.edit { it[PairingStore.Keys.CAMERA_PINS] = setOf(one) }
            store.orderCameras()
            assertEquals("[\"$one\"]", dataStore.data.first()[PairingStore.Keys.CAMERA_ORDER])
            assertEquals(PairedCameras(listOf(one)), store.cameras.first())
            assertEquals(one, store.cameras.first().mainCamera)
        }

    @Test
    fun `nothing paired writes no list`() =
        runBlocking {
            store.orderCameras()
            assertNull(dataStore.data.first()[PairingStore.Keys.CAMERA_ORDER])
        }

    @Test
    fun `the list follows the pins the link checks, never naming a camera that is not pinned`() {
        assertEquals(listOf(two, one), cameraOrderOf(listOf(two, three, one), setOf(one, two)))
        assertEquals(listOf(two, one, three), cameraOrderOf(listOf(two), setOf(three, one, two)))
        assertEquals(emptyList<String>(), cameraOrderOf(null, emptySet()))
    }

    @Test
    fun `a main camera no longer in the list falls back to the first`() {
        assertEquals(one, PairedCameras(listOf(one, two), main = three).mainCamera)
        assertNull(PairedCameras().mainCamera)
    }
}
