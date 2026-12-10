package app.dartsscorer

import android.app.Application
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import app.dartsscorer.camera.PhoneRole
import app.dartsscorer.data.APP_DATABASE_FILE
import app.dartsscorer.data.APP_SCHEMA_VERSION
import app.dartsscorer.data.AppPreferences
import app.dartsscorer.data.PRESERVED_DIRECTORY
import app.dartsscorer.data.SchemaGate
import app.dartsscorer.data.ThemeMode
import app.dartsscorer.data.destructiveMigrationAllowed
import app.dartsscorer.data.preserveBeforeWipe
import app.dartsscorer.data.readUserVersion
import app.dartsscorer.data.schemaGateDecision
import app.dartsscorer.theme.applyThemeMode
import app.dartsscorer.ui.history.sweepHistoryPhotos
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.io.File

/**
 * A database this build cannot open as it stands: the copy is already taken and the original is
 * untouched. [wipeOnConsent] is true only in a build with the destructive fallback; a release build's
 * screen is a dead end that names the copy (ADR-0001).
 */
data class SchemaMismatch(
    val preservedCopy: File,
    val fromVersion: Int,
    val toVersion: Int,
    val wipeOnConsent: Boolean,
)

/**
 * Holds the one [AppContainer] for the process, the preferences the first window needs, and **the
 * launch gate in front of the container** (ADR-0001): [container] is a `lazy` nothing forces before
 * the gate has passed, so no Room object exists while a mismatch waits for its screen.
 */
class MainApplication : Application() {
    /**
     * The scope for work that outlives any screen. `SupervisorJob` so one failed child does not
     * cancel its siblings — the closest JS analogue is `Promise.allSettled` semantics rather than
     * `Promise.all`.
     */
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** The preference store, read before the first window exists to choose the theme. */
    lateinit var preferences: AppPreferences
        private set

    /**
     * The theme mode as it was on disk at process start, so the very first composition paints in the
     * right palette rather than flashing light and repainting.
     */
    var startupThemeMode: ThemeMode = ThemeMode.SYSTEM
        private set

    private val mutableSchemaMismatch = MutableStateFlow<SchemaMismatch?>(null)

    /** Non-null while the schema screen stands in place of the app. */
    val schemaMismatch: StateFlow<SchemaMismatch?> = mutableSchemaMismatch.asStateFlow()

    /** **Nothing may read this while [schemaMismatch] is non-null.** */
    val container: AppContainer by lazy { AppContainer(this, preferences, applicationScope) }

    override fun onCreate() {
        super.onCreate()

        preferences = AppPreferences(preferencesStore)

        // A blocking read, deliberately and exactly once. Everything else about DataStore is a Flow,
        // but this value has to be known before the first window is created — a Flow collected in a
        // composition arrives a frame later, which is a visible light flash for a user who chose
        // dark. One small file read at process start is the cheaper of the two costs.
        startupThemeMode = runBlocking { preferences.themeModeNow() }
        applyThemeMode(startupThemeMode)

        applicationScope.launch(Dispatchers.IO) { sweepHistoryPhotos(cacheDir) }

        val databaseFile = getDatabasePath(APP_DATABASE_FILE)
        val onDisk = readUserVersion(databaseFile)
        when (schemaGateDecision(onDisk)) {
            SchemaGate.Open -> onDatabaseUsable()
            SchemaGate.Consent, SchemaGate.Refuse -> {
                // Copied before anything decides, so the copy exists whichever way the player goes.
                val preserved = preserveBeforeWipe(databaseFile, File(filesDir, PRESERVED_DIRECTORY))
                if (preserved == null) {
                    onDatabaseUsable()
                } else {
                    mutableSchemaMismatch.value =
                        SchemaMismatch(preserved, onDisk, APP_SCHEMA_VERSION, destructiveMigrationAllowed())
                }
            }
        }
    }

    /** Reachable only where continuing is survivable: a release build's screen has no button. */
    fun consentToWipe() {
        mutableSchemaMismatch.value = null
        onDatabaseUsable()
    }

    private fun onDatabaseUsable() {
        settleTipsOnEveryForeground()
        forgetOldPhotosOnAHub()
    }

    /** `phase-H.md` D3, at start-up on the phone that keeps the Photos; a Player's phone has no database to open. */
    private fun forgetOldPhotosOnAHub() {
        // The container is built on the main thread, where the first screen would build it anyway.
        applicationScope.launch(Dispatchers.Main) {
            val container = container
            withContext(Dispatchers.IO) {
                if (container.pairing.role.first() == PhoneRole.HUB) container.visits.forgetOldPhotos()
            }
        }
    }

    /**
     * Play refunds a purchase nobody acknowledged within three days, so a tip that cleared while the
     * app was closed — or was paid just before a process death — is consumed the next time the user
     * opens the app, whichever screen that is (ADR-0007). On *start*, not at process creation: a
     * broadcast starts the process too, and binding Play for those wakes it for nobody.
     */
    private fun settleTipsOnEveryForeground() {
        // Kotlin note: an `object :` expression is an anonymous class instance — the listener object
        // JS would pass inline. Added on the main thread, which `ProcessLifecycleOwner` requires.
        ProcessLifecycleOwner.get().lifecycle.addObserver(
            object : DefaultLifecycleObserver {
                override fun onStart(owner: LifecycleOwner) {
                    applicationScope.launch { container.tipJar.settlePending() }
                }
            },
        )
    }
}
