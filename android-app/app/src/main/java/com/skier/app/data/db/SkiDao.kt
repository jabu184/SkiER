package com.skier.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface SkiDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: SkiSessionEntity): Long

    @Update
    suspend fun updateSession(session: SkiSessionEntity)

    @Query("SELECT * FROM ski_sessions WHERE id = :sessionId")
    suspend fun getSessionById(sessionId: Long): SkiSessionEntity?

    @Query("SELECT * FROM ski_sessions ORDER BY startedAtMs DESC")
    fun observeSessions(): Flow<List<SkiSessionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTrackPoint(point: TrackPointEntity): Long

    @Query("SELECT * FROM track_points WHERE sessionId = :sessionId ORDER BY timestampMs ASC")
    fun observeTrackPoints(sessionId: Long): Flow<List<TrackPointEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSegment(segment: ActivitySegmentEntity): Long

    @Update
    suspend fun updateSegment(segment: ActivitySegmentEntity)

    @Query("SELECT * FROM activity_segments WHERE sessionId = :sessionId ORDER BY startedAtMs DESC")
    fun observeSegments(sessionId: Long): Flow<List<ActivitySegmentEntity>>
}
