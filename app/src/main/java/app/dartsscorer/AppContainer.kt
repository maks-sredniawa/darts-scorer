package app.dartsscorer

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore
import app.dartsscorer.camera.CameraRig
import app.dartsscorer.camera.PairingStore
import app.dartsscorer.camera.pairingStoreFile
import app.dartsscorer.data.APP_DATABASE_FILE
import app.dartsscorer.data.AppPreferences
import app.dartsscorer.data.VisitStore
import app.dartsscorer.data.buildAppDatabase
import app.dartsscorer.link.CameraLinks
import app.dartsscorer.link.CameraServer
import app.dartsscorer.link.HubServer
import app.dartsscorer.link.HubWork
import app.dartsscorer.link.LinkDebug
import app.dartsscorer.link.LinkFinder
import app.dartsscorer.link.LinkIdentity
import app.dartsscorer.link.LinkService
import app.dartsscorer.link.MulticastHold
import app.dartsscorer.link.PlayerCameras
import app.dartsscorer.link.PlayerLink
import app.dartsscorer.link.RemoteLink
import app.dartsscorer.media.MediaFiles
import app.dartsscorer.media.MediaPhotoFiles
import app.dartsscorer.tip.TipJar
import app.dartsscorer.ui.history.RemoteHistory
import app.dartsscorer.ui.roles.PhoneHubWork
import app.dartsscorer.ui.scoreboard.ScoreboardFeed
import app.dartsscorer.ui.scoreboard.SecondScreens
import app.dartsscorer.ui.visit.DeviceVisitPhotos
import app.dartsscorer.ui.visit.RoleVisitLinks
import app.dartsscorer.ui.visit.VisitLinks
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.Instant

/**
 * `internal` rather than private: [MainApplication] holds the one [AppPreferences] over this store
 * and hands it to the container, because the theme has to read a preference before the first window
 * exists.
 *
 * Kotlin note: `by preferencesDataStore(...)` is a property delegate on `Context` — it creates the
 * store once per process and hands the same instance to every caller. Creating a second DataStore
 * over the same file throws, so this must stay the only one.
 */
internal val Context.preferencesStore: DataStore<Preferences> by preferencesDataStore(name = "app_preferences")

/**
 * Manual dependency injection — deliberately not Hilt.
 *
 * At the size a single-developer app reaches, constructing things by hand is clearer than a
 * generated graph: the whole object graph is this file, you can read it top to bottom, and there is
 * no annotation processor round trip in every build. Migrating to Hilt later is mechanical, because
 * everything here is already constructor injection.
 *
 * The rule that makes it work: **nothing constructs its own dependencies.** A ViewModel takes what
 * it needs from here, and only this file calls a constructor.
 * The moment a class reaches for a singleton instead, it stops being testable without a device.
 *
 * Lives at the package root with the app shell: like `Navigation.kt`, it describes how the app hangs
 * together rather than belonging to any one screen.
 */
class AppContainer(
    context: Context,
    val preferences: AppPreferences,
    private val applicationScope: CoroutineScope,
) {
    private val appContext = context.applicationContext

    val media by lazy { MediaFiles(appContext) }

    /** The role, the pins and the camera ask, outside Auto Backup (ADR-0009, decision 4). */
    val pairing by lazy {
        PairingStore(PreferenceDataStoreFactory.create { pairingStoreFile(appContext.noBackupFilesDir) })
    }

    init {
        applicationScope.launch { pairing.orderCameras() }
    }

    /** One per camera screen: it binds to that screen's lifecycle. */
    fun cameraRig() = CameraRig(appContext, media)

    private val identityLock = Mutex()
    private var identity: LinkIdentity? = null

    /** This phone's Keystore key for the link (ADR-0009, decision 4), made on first use. */
    suspend fun linkIdentity(): LinkIdentity =
        identityLock.withLock {
            identity ?: withContext(Dispatchers.IO) { LinkIdentity.load() }.also { identity = it }
        }

    private fun multicastHold() = MulticastHold(appContext) { LinkDebug.skipMulticastLock.value }

    /** One for every camera link, so their resolves take turns as `resolveService` needs before API 34. */
    private val cameraFinder by lazy { LinkFinder(appContext, multicastHold(), LinkService.CAMERA) }

    private fun newPlayerLink() =
        PlayerLink(::linkIdentity, cameraFinder, BuildConfig.VERSION_NAME, LinkDebug.target, LinkDebug.ACCEPTS_LOOPBACK)

    /** *Add a mounted camera*'s pairing link: it pairs, and the camera paired then has its own in [cameraLinks]. */
    val playerLink by lazy { newPlayerLink() }

    /**
     * One link per paired camera for the app, so the screens that talk to the Mounted cameras share
     * each connection and state; each runs only while a screen collects it, and the last screen to
     * start it has it.
     */
    val cameraLinks by lazy { CameraLinks { newPlayerLink() } }

    /** One per camera screen: it listens only while that screen is in front. */
    fun cameraServer() =
        CameraServer(
            appContext,
            ::linkIdentity,
            pairing,
            BuildConfig.VERSION_NAME,
            LinkDebug.ACCEPTS_LOOPBACK,
        ) { LinkDebug.skipMulticastLock.value }

    /** Room, built on first use; [MainApplication] forces nothing here before the launch gate passes (ADR-0001). */
    private val database by lazy { buildAppDatabase(appContext) }

    /** The Hub's Visits and a Remote's waiting ones; creates the database only by writing (`phase-H.md` D5 (b)). */
    val visits by lazy {
        VisitStore(
            dao = { database.visitDao() },
            exists = { appContext.getDatabasePath(APP_DATABASE_FILE).exists() },
            files = MediaPhotoFiles(media),
        )
    }

    /** The Remote's link to its Hub, shared by the Visit screen and History (ADR-0010, decision 3). */
    val remoteLink by lazy {
        RemoteLink(
            ::linkIdentity,
            LinkFinder(appContext, multicastHold(), LinkService.HUB),
            BuildConfig.VERSION_NAME,
            LinkDebug.hubTarget,
            LinkDebug.ACCEPTS_LOOPBACK,
            outbox = visits,
        )
    }

    /** The Remote's History: its Hub's pages and the Visits waiting here (`phase-H.md` §5). */
    val remoteHistory by lazy { RemoteHistory(remoteLink, visits, pairing.hubPin, appContext.cacheDir) }

    /** Holds the model, so it outlives the Visit screen and is mapped only when the first Photo needs it. */
    val visitPhotos by lazy { DeviceVisitPhotos(appContext, media, kept = visits::keptPathsNow) }

    /** What the Visit screen takes with and reads through, by this phone's role (`phase-H.md` §5). */
    val visitLinks: VisitLinks by lazy {
        RoleVisitLinks(pairing, cameraLinks, visitPhotos, remoteLink, visits, applicationScope)
    }

    /** The last Visit the Scoreboard shows, published by the Visit screen (`phase-T.md` §3). */
    val scoreboard = ScoreboardFeed()

    /** The presentation display Android offers, for the Scoreboard, Settings and the Visit screen's chip. */
    val secondScreens by lazy { SecondScreens(appContext, applicationScope) }

    /** One per Hub screen: the Player's phone's camera links and reading, done for the Remote. */
    fun hubWork() = PhoneHubWork(appContext, PlayerCameras(pairing.cameras, cameraLinks), visitPhotos)

    /** One per Hub screen: it listens only while that screen is in front (ADR-0010, decision 10). */
    fun hubServer(work: HubWork) =
        HubServer(
            appContext,
            ::linkIdentity,
            pairing,
            BuildConfig.VERSION_NAME,
            LinkDebug.ACCEPTS_LOOPBACK,
            { LinkDebug.skipMulticastLock.value },
            work,
            visits,
        )

    /**
     * The tip (ADR-0007). Here rather than in a `ViewModel` because a purchase can finish after the
     * screen that opened Play's sheet is gone, and it still has to be consumed — see [TipJar].
     */
    val tipJar = TipJar(appContext, applicationScope)

    /** When this package was first installed on this phone — the tip ask's clock, not a restore's. */
    val installedAt: Instant by lazy {
        val packageManager = appContext.packageManager
        val info =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.getPackageInfo(appContext.packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                packageManager.getPackageInfo(appContext.packageName, 0)
            }
        Instant.ofEpochMilli(info.firstInstallTime)
    }
}
