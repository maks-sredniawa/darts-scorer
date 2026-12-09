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
 * camera role with stale pins.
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
    fun `the Player's phone pins cameras as a list, and unpairing clears it`() =
        runBlocking {
            assertEquals(emptySet<String>(), store.cameraPins.first())
            store.pinCamera("AB".repeat(32))
            assertEquals(setOf("AB".repeat(32)), store.cameraPins.first())
            store.unpairCameras()
            assertEquals(emptySet<String>(), store.cameraPins.first())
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
}
