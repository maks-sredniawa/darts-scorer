package app.dartsscorer.camera

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import kotlinx.coroutines.flow.Flow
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

    /** On the Player's phone, the fingerprints of the Mounted cameras it pairs with; one in phase G. */
    val cameraPins: Flow<Set<String>> = store.data.map { it[Keys.CAMERA_PINS] ?: emptySet() }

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

    suspend fun pinCamera(fingerprint: String) {
        store.edit { it[Keys.CAMERA_PINS] = (it[Keys.CAMERA_PINS] ?: emptySet()) + fingerprint }
    }

    suspend fun unpairCameras() {
        store.edit { it.remove(Keys.CAMERA_PINS) }
    }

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
