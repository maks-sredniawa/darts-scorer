package app.dartsscorer.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
abstract class VisitDao {
    /** -1 when a Visit with this id is already stored, which is how a repeated push stores nothing. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun insertVisit(visit: VisitEntity): Long

    @Insert
    abstract suspend fun insertPhoto(photo: PhotoEntity)

    /** False, and nothing written, when the Visit was already there. */
    @Transaction
    open suspend fun insertWhole(
        visit: VisitEntity,
        photos: List<PhotoEntity>,
    ): Boolean {
        if (insertVisit(visit) == -1L) return false
        photos.forEach { insertPhoto(it) }
        return true
    }

    /** Only a higher revision replaces the stored one (ADR-0010, decision 2); the rows changed. */
    @Query(
        "UPDATE visit SET darts = :darts, score = :score, entered = :entered, revision = :revision " +
            "WHERE id = :id AND revision < :revision",
    )
    abstract suspend fun edit(
        id: String,
        revision: Int,
        entered: Boolean,
        score: Int,
        darts: String,
    ): Int

    /** [edit], and the Photo whose reading scores the Visit, chosen on the Remote. */
    @Query(
        "UPDATE visit SET darts = :darts, score = :score, entered = :entered, revision = :revision, " +
            "scoring = :scoring WHERE id = :id AND revision < :revision",
    )
    abstract suspend fun editScoring(
        id: String,
        revision: Int,
        entered: Boolean,
        score: Int,
        darts: String,
        scoring: Int,
    ): Int

    /** Another camera's reading in place of the stored one, only while nothing has corrected it. */
    @Query("UPDATE visit SET scoring = :scoring, score = :score, darts = :darts WHERE id = :id AND revision = 0")
    abstract suspend fun rescore(
        id: String,
        scoring: Int,
        score: Int,
        darts: String,
    ): Int

    @Query("SELECT revision FROM visit WHERE id = :id")
    abstract suspend fun revision(id: String): Int?

    @Query("SELECT * FROM visit WHERE id = :id")
    abstract suspend fun visit(id: String): VisitEntity?

    @Query("SELECT * FROM visit WHERE waiting = 0 AND read_at < :before ORDER BY read_at DESC LIMIT :limit")
    abstract suspend fun page(
        before: Long,
        limit: Int,
    ): List<VisitEntity>

    @Query("SELECT * FROM visit WHERE waiting = 1 ORDER BY read_at DESC")
    abstract fun waiting(): Flow<List<VisitEntity>>

    @Query("SELECT * FROM visit WHERE waiting = 1 ORDER BY read_at")
    abstract suspend fun waitingNow(): List<VisitEntity>

    @Query("SELECT * FROM photo WHERE visit_id IN (:visitIds) ORDER BY position")
    abstract suspend fun photosOf(visitIds: List<String>): List<PhotoEntity>

    @Query("SELECT * FROM photo WHERE id = :id")
    abstract suspend fun photo(id: String): PhotoEntity?

    @Query("DELETE FROM visit WHERE id = :id")
    abstract suspend fun delete(id: String): Int

    @Query(
        "SELECT photo.id AS id, photo.path AS path, photo.thumbnail AS thumbnail, visit.read_at AS readAt " +
            "FROM photo JOIN visit ON visit.id = photo.visit_id " +
            "WHERE photo.path IS NOT NULL OR photo.thumbnail IS NOT NULL",
    )
    abstract suspend fun keptPhotos(): List<KeptPhoto>

    @Query(
        "SELECT photo.id AS id, photo.path AS path, photo.thumbnail AS thumbnail, visit.read_at AS readAt " +
            "FROM photo JOIN visit ON visit.id = photo.visit_id " +
            "WHERE photo.path IS NOT NULL OR photo.thumbnail IS NOT NULL",
    )
    abstract fun keptPhotosChanges(): Flow<List<KeptPhoto>>

    /** Blocking, for the Visit screen's start-up sweep, which runs on IO and must leave these alone. */
    @Query(
        "SELECT path FROM photo WHERE path IS NOT NULL UNION SELECT thumbnail FROM photo WHERE thumbnail IS NOT NULL",
    )
    abstract fun keptPathsNow(): List<String>

    @Query("UPDATE photo SET path = NULL, thumbnail = NULL WHERE id = :id")
    abstract suspend fun forgetFiles(id: String)
}
