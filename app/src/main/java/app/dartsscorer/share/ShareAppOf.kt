package app.dartsscorer.share

import android.content.Context
import app.dartsscorer.BuildConfig
import app.dartsscorer.scoring.LiteRtDartModel
import app.dartsscorer.scoring.LiteRtModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.security.MessageDigest

/** This build as a Sent Photo names it; hashing the two model files reads about 25 MB, so off the main thread. */
suspend fun shareApp(context: Context): ShareApp =
    withContext(Dispatchers.IO) {
        ShareApp(
            versionName = BuildConfig.VERSION_NAME,
            versionCode = BuildConfig.VERSION_CODE,
            keypointModel = context.assets.open(LiteRtModel.MODEL_ASSET).use(::sha256),
            wholeDartModel = context.assets.open(LiteRtDartModel.MODEL_ASSET).use(::sha256),
        )
    }

internal fun sha256(input: InputStream): String {
    val digest = MessageDigest.getInstance("SHA-256")
    val buffer = ByteArray(1 shl 16)
    while (true) {
        val read = input.read(buffer)
        if (read < 0) break
        digest.update(buffer, 0, read)
    }
    return digest.digest().hex()
}
