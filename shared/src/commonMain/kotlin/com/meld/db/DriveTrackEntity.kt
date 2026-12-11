package com.meld.db

import androidx.room3.Dao
import androidx.room3.Entity
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.PrimaryKey
import androidx.room3.Query
import kotlinx.coroutines.flow.Flow

/**
 * An audio file indexed from a user-selected Google Drive folder.
 */
@Entity(tableName = "drive_track")
data class DriveTrackEntity(
    @PrimaryKey val fileId: String,
    val name: String,
    val title: String,
    val artist: String?,
    val album: String?,
    val folderPath: String,
    val mimeType: String,
    val sizeBytes: Long,
    val durationSeconds: Long?,
    val modifiedTime: String?,
    val indexedAt: Long,
)

@Dao
interface DriveTrackDao {
    @Query("SELECT * FROM drive_track ORDER BY title COLLATE NOCASE ASC")
    fun allFlow(): Flow<List<DriveTrackEntity>>

    @Query("SELECT * FROM drive_track ORDER BY title COLLATE NOCASE ASC")
    suspend fun all(): List<DriveTrackEntity>

    @Query("SELECT * FROM drive_track WHERE fileId = :fileId")
    suspend fun get(fileId: String): DriveTrackEntity?

    @Query("SELECT COUNT(*) FROM drive_track")
    fun countFlow(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(tracks: List<DriveTrackEntity>)

    @Query("DELETE FROM drive_track")
    suspend fun clearAll()
}
