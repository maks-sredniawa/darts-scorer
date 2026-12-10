package app.dartsscorer.media

import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/** A kept Photo's two files, relative to `filesDir`. */
data class StoredFiles(
    val photo: String,
    val thumbnail: String,
)

/** What the Visit store asks of [MediaFiles], behind an interface so the store is tested on the JVM. */
interface PhotoFiles {
    /** The Photo then its thumbnail, both from [jpeg]. */
    suspend fun keep(jpeg: ByteArray): StoredFiles

    /** A stored Photo copied into files of its own, and a thumbnail made from it. */
    suspend fun copy(photo: String): StoredFiles

    /** Null when the file is missing, which a restore legitimately leaves. */
    suspend fun read(path: String): ByteArray?

    suspend fun size(path: String): Long

    fun delete(path: String)
}

class MediaPhotoFiles(
    private val media: MediaFiles,
) : PhotoFiles {
    override suspend fun keep(jpeg: ByteArray): StoredFiles {
        val photo = media.persist(jpeg, MediaKind.Photo).path
        val thumbnail =
            try {
                media.persist(jpeg, MediaKind.Thumbnail).path
            } catch (e: IOException) {
                media.delete(photo)
                throw e
            }
        return StoredFiles(photo, thumbnail)
    }

    override suspend fun copy(photo: String): StoredFiles {
        val copy = media.copy(photo, MediaKind.Photo)
        val thumbnail =
            try {
                media.persist(Uri.fromFile(media.resolve(copy)), MediaKind.Thumbnail).path
            } catch (e: IOException) {
                media.delete(copy)
                throw e
            }
        return StoredFiles(copy, thumbnail)
    }

    override suspend fun read(path: String): ByteArray? =
        withContext(Dispatchers.IO) { media.resolve(path).takeIf(File::isFile)?.readBytes() }

    override suspend fun size(path: String): Long = withContext(Dispatchers.IO) { media.resolve(path).length() }

    override fun delete(path: String) {
        media.delete(path)
    }
}
