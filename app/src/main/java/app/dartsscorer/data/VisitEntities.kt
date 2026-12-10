package app.dartsscorer.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** Which phone read a Visit: the Hub, or its Remote while the Hub was away (ADR-0010, decision 9). Stored by name. */
enum class ReadOn {
    HUB,
    REMOTE,
}

/**
 * One Visit (ADR-0010, decision 7). [darts] is the corrected Visit as JSON ([StoredDart]), at
 * [revision]: the reading is revision 0, and only a higher one replaces it. [scoring] is the position
 * of the Photo whose reading scores it. [waiting] marks a Visit a Remote read in fallback, kept until
 * its Hub acknowledges it.
 */
@Entity(tableName = "visit", indices = [Index("read_at")])
data class VisitEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "read_at") val readAt: Long,
    @ColumnInfo(name = "read_on") val readOn: ReadOn,
    @ColumnInfo(name = "read_by") val readBy: String,
    val scoring: Int,
    val score: Int,
    val darts: String,
    val revision: Int,
    val entered: Boolean,
    val waiting: Boolean,
)

/**
 * One Photo of a Visit, [position] in the Visit's order. [camera] is the Mounted camera's fingerprint,
 * null for a handheld Photo. [path] and [thumbnail] are relative (`photos/<uuid>.jpg`) and null once
 * retention or *Delete all Photos* removed the files; the row stays. [reading] is the app's reading as
 * JSON ([StoredReading]), in the pixels of a [width]×[height] Photo.
 */
@Entity(
    tableName = "photo",
    foreignKeys = [
        ForeignKey(
            entity = VisitEntity::class,
            parentColumns = ["id"],
            childColumns = ["visit_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["visit_id", "position"], unique = true)],
)
data class PhotoEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "visit_id") val visitId: String,
    val position: Int,
    val camera: String?,
    val path: String?,
    val thumbnail: String?,
    val width: Int,
    val height: Int,
    @ColumnInfo(name = "board_found") val boardFound: Boolean,
    val reading: String,
)

/** A Photo whose files are still on the phone, with its Visit's date, which retention reads. */
data class KeptPhoto(
    val id: String,
    val path: String?,
    val thumbnail: String?,
    val readAt: Long,
)
