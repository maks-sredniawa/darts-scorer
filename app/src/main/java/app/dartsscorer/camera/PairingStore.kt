package app.dartsscorer.camera

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import java.io.File

/**
 * What this phone is to the Mounted camera feature and the Hub (ADR-0009, decision 9; ADR-0010,
 * decision 1). Stored by name. [PLAYER] is the Player's phone, Hub and Remote in one, and the default.
 */
enum class PhoneRole {
    PLAYER,
    MOUNTED_CAMERA,
    HUB,
    REMOTE,
}

/** Whether the Mounted camera fires its flash for each Photo (ADR-0009, the 2026-12-09 amendment). Stored by name. */
enum class CameraLight {
    OFF,
    EACH_PHOTO,
}

/**
 * Where the pairing store lives: `noBackupFilesDir`, never under `filesDir`, whose `datastore/` both
 * backup rule files include whole (ADR-0009, decision 4).
 */
fun pairingStoreFile(noBackupFilesDir: File): File = File(noBackupFilesDir, "pairing.preferences_pb")

/**
 * The role, the pins, the camera ask and the camera's light: what belongs to this phone and must not
 * come back on another one from a backup. A restored phone starts unpaired, since its Keystore key did
 * not travel with it, and a runtime grant never travels, so neither does the record of having asked for
 * one. Whether a flash helps depends on this phone's flash and where it is mounted.
 */
class PairingStore(
    private val store: DataStore<Preferences>,
) {
    internal object Keys {
        val ROLE = stringPreferencesKey("role")
        val PLAYER_PIN = stringPreferencesKey("player_pin")
        val CAMERA_ASKED = booleanPreferencesKey("camera_asked")
        val CAMERA_PINS = stringSetPreferencesKey("camera_pins")
        val CAMERA_ORDER = stringPreferencesKey("camera_order")
        val MAIN_CAMERA = stringPreferencesKey("main_camera")
        val CAMERA_LIGHT = stringPreferencesKey("camera_light")
        val REMOTE_PINS = stringPreferencesKey("remote_pins")
        val HUB_PIN = stringPreferencesKey("hub_pin")
    }

    val role: Flow<PhoneRole> =
        store.data.map { prefs ->
            prefs[Keys.ROLE]?.let { name -> runCatching { enumValueOf<PhoneRole>(name) }.getOrNull() }
                ?: PhoneRole.PLAYER
        }

    /** On a Mounted camera, the fingerprint of the Player's phone it answers, or null while unpaired. */
    val playerPin: Flow<String?> = store.data.map { it[Keys.PLAYER_PIN] }

    /** On a Hub or Player's phone, the fingerprints of the Mounted cameras it pairs with: the pins the link checks. */
    val cameraPins: Flow<Set<String>> = store.data.map { it[Keys.CAMERA_PINS] ?: emptySet() }

    /** The same cameras in pairing order, with the main one (ADR-0010, decision 4). */
    val cameras: Flow<PairedCameras> =
        store.data
            .map { prefs -> PairedCameras(prefs.cameraOrder(), prefs[Keys.MAIN_CAMERA]) }
            .distinctUntilChanged()

    /**
     * On a Hub, the Remotes it answers: a JSON list of fingerprints, one element while a Hub takes one
     * Remote, so a second needs no migration (ADR-0010, decision 5).
     */
    val remotePins: Flow<List<String>> =
        store.data.map { prefs ->
            prefs[Keys.REMOTE_PINS]?.let { runCatching { Json.decodeFromString<List<String>>(it) }.getOrNull() }
                ?: emptyList()
        }

    /** On a Remote, the fingerprint of its Hub, or null while unpaired. */
    val hubPin: Flow<String?> = store.data.map { it[Keys.HUB_PIN] }

    /** Whether the handheld *Take a Photo* has asked for `CAMERA` on this phone (`phase-G.md` D5). */
    val cameraAsked: Flow<Boolean> = store.data.map { it[Keys.CAMERA_ASKED] ?: false }

    val cameraLight: Flow<CameraLight> =
        store.data.map { prefs ->
            prefs[Keys.CAMERA_LIGHT]?.let { name -> runCatching { enumValueOf<CameraLight>(name) }.getOrNull() }
                ?: CameraLight.OFF
        }

    suspend fun setRole(role: PhoneRole) {
        store.edit { it[Keys.ROLE] = role.name }
    }

    suspend fun pinPlayer(payload: PairingPayload) {
        store.edit { it[Keys.PLAYER_PIN] = payload.fingerprint }
    }

    suspend fun unpairPlayer() {
        store.edit { it.remove(Keys.PLAYER_PIN) }
    }

    /** Appends the camera to the list; false, and nothing stored, when [MAX_CAMERAS] are paired already. */
    suspend fun pinCamera(fingerprint: String): Boolean {
        var pinned = false
        store.edit { prefs ->
            val order = prefs.cameraOrder()
            if (fingerprint in order) {
                pinned = true
            } else if (order.size < MAX_CAMERAS) {
                prefs[Keys.CAMERA_PINS] = (prefs[Keys.CAMERA_PINS] ?: emptySet()) + fingerprint
                prefs[Keys.CAMERA_ORDER] = Json.encodeToString(order + fingerprint)
                pinned = true
            }
        }
        return pinned
    }

    /**
     * The rest keep their order and close up; unpairing the main camera clears [Keys.MAIN_CAMERA], so
     * the first in the list is main and the same phone paired again comes back last and not main.
     */
    suspend fun unpairCamera(fingerprint: String) {
        store.edit { prefs ->
            val pins = (prefs[Keys.CAMERA_PINS] ?: emptySet()) - fingerprint
            if (pins.isEmpty()) prefs.remove(Keys.CAMERA_PINS) else prefs[Keys.CAMERA_PINS] = pins
            prefs[Keys.CAMERA_ORDER] = Json.encodeToString(prefs.cameraOrder() - fingerprint)
            if (prefs[Keys.MAIN_CAMERA] == fingerprint) prefs.remove(Keys.MAIN_CAMERA)
        }
    }

    suspend fun unpairCameras() {
        store.edit {
            it.remove(Keys.CAMERA_PINS)
            it.remove(Keys.CAMERA_ORDER)
            it.remove(Keys.MAIN_CAMERA)
        }
    }

    /** Leaves the list alone, so choosing the main camera never renumbers one. */
    suspend fun setMainCamera(fingerprint: String) {
        store.edit { prefs -> if (fingerprint in prefs.cameraOrder()) prefs[Keys.MAIN_CAMERA] = fingerprint }
    }

    /** At start-up: a phone updated from phase G has its one pin and no list yet. */
    suspend fun orderCameras() {
        store.edit { prefs ->
            val stored = prefs.storedOrder()
            val order = prefs.cameraOrder()
            if (stored != order && (stored != null || order.isNotEmpty())) {
                prefs[Keys.CAMERA_ORDER] = Json.encodeToString(order)
            }
        }
    }

    private fun Preferences.storedOrder(): List<String>? =
        this[Keys.CAMERA_ORDER]?.let { runCatching { Json.decodeFromString<List<String>>(it) }.getOrNull() }

    private fun Preferences.cameraOrder(): List<String> =
        cameraOrderOf(
            storedOrder(),
            this[Keys.CAMERA_PINS] ?: emptySet(),
        )

    /** One Remote per Hub: pairing another replaces it. */
    suspend fun pinRemote(fingerprint: String) {
        store.edit { it[Keys.REMOTE_PINS] = Json.encodeToString(listOf(fingerprint)) }
    }

    suspend fun unpairRemotes() {
        store.edit { it.remove(Keys.REMOTE_PINS) }
    }

    suspend fun pinHub(fingerprint: String) {
        store.edit { it[Keys.HUB_PIN] = fingerprint }
    }

    suspend fun unpairHub() {
        store.edit { it.remove(Keys.HUB_PIN) }
    }

    suspend fun setCameraLight(light: CameraLight) {
        store.edit { it[Keys.CAMERA_LIGHT] = light.name }
    }

    suspend fun markCameraAsked() {
        store.edit { it[Keys.CAMERA_ASKED] = true }
    }

    companion object {
        const val TAG = "MountedCamera"
    }
}
