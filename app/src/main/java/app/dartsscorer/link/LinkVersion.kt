package app.dartsscorer.link

import app.dartsscorer.camera.PhoneRole

/** What two ends of a link do about their versions (ADR-0010, decision 6). */
sealed interface LinkVersion {
    data class Run(
        val version: Int,
    ) : LinkVersion

    /** This phone is below the link's floor: *Update Darts Scorer on* this phone. */
    data object UpdateThis : LinkVersion

    /** The other phone is below the floor. */
    data object UpdateOther : LinkVersion
}

/** The lower of the two versions, as long as it is at least [floor]; below it, the phone to update. */
fun linkVersion(
    own: Int,
    peer: Int,
    floor: Int,
): LinkVersion =
    when {
        own < floor -> LinkVersion.UpdateThis
        peer < floor -> LinkVersion.UpdateOther
        else -> LinkVersion.Run(minOf(own, peer))
    }

/**
 * The camera link is pinned rather than negotiated: a 0.5.0 build reads only [CAMERA_LINK_VERSION],
 * so every end writes it and accepts nothing else.
 */
fun cameraLinkAccepts(peer: Int): Boolean = peer == CAMERA_LINK_VERSION

/** The version a `HELLO` says it speaks, foreign or not; null for any other frame. */
val Frame.helloVersion: Int?
    get() =
        when (this) {
            is Frame.Hello -> version
            is Frame.ForeignHello -> version
            else -> null
        }

/** Every camera-link `HELLO`, from a phone or a camera alike, carries [CAMERA_LINK_VERSION]. */
fun cameraHello(
    role: PhoneRole,
    appVersion: String,
    nonce: ByteArray? = null,
    proof: ByteArray? = null,
): Frame.Hello = Frame.Hello(CAMERA_LINK_VERSION, role, appVersion, nonce, proof)

/** A Remote-link `HELLO` carries the highest version this build speaks. */
fun remoteHello(
    role: PhoneRole,
    appVersion: String,
    nonce: ByteArray? = null,
    proof: ByteArray? = null,
): Frame.Hello = Frame.Hello(LINK_VERSION, role, appVersion, nonce, proof)
