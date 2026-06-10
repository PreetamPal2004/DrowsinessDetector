package com.drowsiness.detector.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

/**
 * Data Access Object for detection events.
 * Provides reactive queries via Flow for real-time UI updates.
 */
@Dao
interface DetectionEventDao {

    @Insert
    suspend fun insert(event: DetectionEvent): Long

    @Query("SELECT * FROM detection_events ORDER BY timestamp DESC")
    fun getAllEvents(): Flow<List<DetectionEvent>>

    @Query("SELECT * FROM detection_events ORDER BY timestamp DESC LIMIT :limit")
    fun getRecentEvents(limit: Int): Flow<List<DetectionEvent>>

    @Query("SELECT COUNT(*) FROM detection_events WHERE timestamp >= :since")
    fun getEventCountSince(since: Long): Flow<Int>

    @Query("SELECT COUNT(*) FROM detection_events WHERE type = :type AND timestamp >= :since")
    fun getEventCountByTypeSince(type: String, since: Long): Flow<Int>

    @Query("SELECT COUNT(DISTINCT date(timestamp / 1000, 'unixepoch', 'localtime')) FROM detection_events")
    fun getTotalSessionDays(): Flow<Int>

    @Query("SELECT * FROM detection_events WHERE timestamp >= :since ORDER BY timestamp DESC")
    fun getEventsSince(since: Long): Flow<List<DetectionEvent>>

    @Query("DELETE FROM detection_events")
    suspend fun deleteAll()
}
