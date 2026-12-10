package app.dartsscorer.ui.visit

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.dartsscorer.camera.PairingStore
import app.dartsscorer.camera.PhoneRole
import app.dartsscorer.data.VisitStore
import app.dartsscorer.link.CameraLinks
import app.dartsscorer.link.LinkFinder
import app.dartsscorer.link.LinkIdentity
import app.dartsscorer.link.LinkService
import app.dartsscorer.link.MulticastHold
import app.dartsscorer.link.PlayerLink
import app.dartsscorer.link.PlayerLinkState
import app.dartsscorer.link.RemoteLink
import app.dartsscorer.media.MediaFiles
import app.dartsscorer.media.MediaPhotoFiles
import app.dartsscorer.scoring.Located
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * phase-3.md D5: on a Remote the Sample Photo is read on the phone itself, never sent to the Hub. The Hub
 * path waits for the link and then keeps a waiting Visit, so taking it fails on the timeout or the store.
 */
@RunWith(AndroidJUnit4::class)
class RemoteSampleTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val root = File(context.cacheDir, "remote-sample")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @After
    fun cleanUp() {
        scope.cancel()
        root.deleteRecursively()
    }

    @Test
    fun aRemoteReadsTheSampleItselfAndNeverAsksItsHub() =
        runBlocking {
            val pairing = PairingStore(PreferenceDataStoreFactory.create { File(root, "pairing.preferences_pb") })
            pairing.setRole(PhoneRole.REMOTE)
            var storeOpened = false
            val visits =
                VisitStore(
                    dao = {
                        storeOpened = true
                        throw AssertionError("the Sample was kept for the Hub")
                    },
                    exists = { false },
                    files = MediaPhotoFiles(MediaFiles(context, root)),
                )
            val remote = RemoteLink(noIdentity, finder(LinkService.HUB), "test", MutableStateFlow(null), false)
            val cameras =
                CameraLinks {
                    PlayerLink(
                        noIdentity,
                        finder(LinkService.CAMERA),
                        "test",
                        MutableStateFlow(null),
                        false,
                    )
                }
            val base = ReadsHere()
            val links = RoleVisitLinks(pairing, cameras, base, remote, visits, scope)
            withTimeout(WAIT_MILLIS) { links.hub.first { it != null } }

            val reading = withTimeout(WAIT_MILLIS) { links.photos.readOnThisPhone(PHOTO) }

            assertFalse(checkNotNull(reading).readHere)
            assertEquals(listOf(PHOTO), base.reads)
            assertFalse(storeOpened)
            assertEquals(PlayerLinkState.LOOKING, remote.state.value)
        }

    private fun finder(kind: LinkService) = LinkFinder(context, MulticastHold(context) { true }, kind)

    private class ReadsHere : VisitPhotos {
        val reads = mutableListOf<String>()

        override suspend fun read(photo: String): PhotoReading {
            reads += photo
            return PhotoReading(1, 1, Located(toBoard = null))
        }

        override suspend fun readOnThisPhone(photo: String): PhotoReading = read(photo)

        override fun newCameraTarget(): String = error("unused")

        override fun cameraTargets(): List<String> = emptyList()

        override fun discardCameraTarget(target: String) = Unit

        override suspend fun receive(jpeg: ByteArray): String = error("unused")

        override suspend fun persist(source: String): String = error("unused")

        override fun storedPhotos(): List<String> = emptyList()

        override fun delete(photo: String) = Unit

        override fun resolve(photo: String): File = File(photo)

        override suspend fun sample(): String = error("unused")

        override fun keep(
            visit: VisitPhase.Shown,
            removed: List<ShownDart>,
        ) = Unit

        override fun keepNoBoard(visit: VisitPhase.NoBoard) = Unit
    }

    private companion object {
        const val PHOTO = "photos/sample.jpg"

        /** Under `RoleVisitLinks`' wait for the Hub, so the Hub path fails here rather than falling back. */
        const val WAIT_MILLIS = 3_000L

        val noIdentity: suspend () -> LinkIdentity = { throw AssertionError("the link was started") }
    }
}
