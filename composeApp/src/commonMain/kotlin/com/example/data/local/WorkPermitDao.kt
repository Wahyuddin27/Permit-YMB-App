package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.model.WorkPermitSubmission
import kotlinx.coroutines.flow.Flow

@Dao
interface WorkPermitDao {
    @Query("SELECT * FROM work_permit_submissions ORDER BY createdAtMillis DESC")
    fun observeAll(): Flow<List<WorkPermitSubmission>>

    @Query("SELECT COUNT(*) FROM work_permit_submissions")
    fun observeTotalCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM work_permit_submissions WHERE syncStatus = :syncedStatus")
    fun observeSyncedCount(syncedStatus: String): Flow<Int>

    @Query("SELECT COUNT(*) FROM work_permit_submissions WHERE syncStatus != :syncedStatus")
    fun observePendingCount(syncedStatus: String): Flow<Int>

    @Query("SELECT COUNT(*) FROM work_permit_submissions WHERE syncStatus = :failedStatus")
    fun observeFailedCount(failedStatus: String): Flow<Int>

    @Query("SELECT * FROM work_permit_submissions WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): WorkPermitSubmission?

    @Query("SELECT * FROM work_permit_submissions WHERE syncStatus IN (:statuses) ORDER BY createdAtMillis ASC")
    suspend fun getByStatuses(statuses: List<String>): List<WorkPermitSubmission>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(submission: WorkPermitSubmission): Long

    @Query(
        """
        UPDATE work_permit_submissions
        SET syncStatus = :status,
            syncMessage = :message,
            sheetRowTimestamp = :rowTimestamp,
            retryCount = :retryCount,
            lastSyncAttemptMillis = :lastSyncAttemptMillis
        WHERE id = :id
        """
    )
    suspend fun updateSyncResult(
        id: Long,
        status: String,
        message: String,
        rowTimestamp: String,
        retryCount: Int,
        lastSyncAttemptMillis: Long?,
    )

    @Query("DELETE FROM work_permit_submissions WHERE id = :id")
    suspend fun deleteById(id: Long)
}
