/*
 * YumaPlayer (2026) | Modified work by MuwMix
 * ArchiveTune (2026) | Original work by © Rukamori
 * GPL-3.0 License | Contributors: see git history
 */

package re.muwmix.yuma.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import re.muwmix.yuma.db.entities.FormatEntity
import re.muwmix.yuma.db.entities.LyricsEntity

@Dao
interface LyricsDao {
    @Transaction
    @Query("SELECT * FROM format WHERE id = :id")
    fun format(id: String?): Flow<FormatEntity?>

    @Query("SELECT * FROM format WHERE id = :id LIMIT 1")
    fun getFormatById(id: String): FormatEntity?

    @Query("SELECT * FROM format WHERE id IN (:ids)")
    suspend fun getFormatsByIds(ids: List<String>): List<FormatEntity>

    @Transaction
    @Query("SELECT * FROM lyrics WHERE id = :id")
    fun lyrics(id: String?): Flow<LyricsEntity?>

    @Transaction
    @Query("SELECT * FROM lyrics WHERE id = :id LIMIT 1")
    suspend fun getLyricsById(id: String): LyricsEntity?

    @Transaction
    @Query("SELECT * FROM lyrics WHERE id IN (:ids)")
    suspend fun getLyricsByIds(ids: List<String>): List<LyricsEntity>

    @Query("DELETE FROM lyrics")
    fun clearAllLyrics()

    @Upsert
    fun upsert(lyrics: LyricsEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    fun insert(lyrics: LyricsEntity): Long

    @Transaction
    fun insertLyricsIfAbsent(
        id: String,
        lyrics: String,
        source: String = LyricsEntity.Source.REMOTE.value,
        updatedAt: Long = System.currentTimeMillis(),
    ) {
        insert(
            LyricsEntity(
                id = id,
                lyrics = lyrics,
                source = source,
                updatedAt = updatedAt,
            ),
        )
    }

    @Transaction
    fun replaceLyrics(
        id: String,
        lyrics: String,
        source: String,
        updatedAt: Long = System.currentTimeMillis(),
    ) {
        upsert(
            LyricsEntity(
                id = id,
                lyrics = lyrics,
                source = source,
                updatedAt = updatedAt,
            ),
        )
    }

    @Upsert
    fun upsert(format: FormatEntity)

    @Query("DELETE FROM format WHERE id = :id")
    fun deleteFormatById(id: String)

    @Query("DELETE FROM format WHERE id NOT IN (SELECT id FROM song) AND CASE WHEN SUBSTR(id, -5) = '_FLAC' THEN SUBSTR(id, 1, LENGTH(id) - 5) WHEN SUBSTR(id, -9) = '_YT_MUSIC' THEN SUBSTR(id, 1, LENGTH(id) - 9) ELSE id END NOT IN (SELECT id FROM song)")
    fun pruneFormats()

    @Delete
    fun delete(lyrics: LyricsEntity)
}
