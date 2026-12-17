package com.skier.app.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "ski_sessions")
data class SkiSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val resortId: String = "val_thorens_orelle",
    val startedAtMs: Long,
    val endedAtMs: Long? = null,
    val totalVerticalDropM: Double = 0.0,
    val totalDistanceM: Double = 0.0,
    val maxSpeedKmh: Float = 0f,
    val runCount: Int = 0,
    val liftCount: Int = 0,
    val status: String = "ACTIVE" // ACTIVE | PAUSED | COMPLETED
)

@Entity(
    tableName = "track_points",
    foreignKeys = [
        ForeignKey(
            entity = SkiSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("sessionId"), Index("timestampMs")]
)
data class TrackPointEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val sessionId: Long,
    val timestampMs: Long,
    val lat: Double,
    val lon: Double,
    val gpsAltitudeM: Double,
    val fusedAltitudeM: Double,
    val pressureHpa: Float? = null,
    val speedMps: Float,
    val accuracyM: Float,
    val activityState: String // IDLE | LIFT | RUN
)

@Entity(
    tableName = "activity_segments",
    foreignKeys = [
        ForeignKey(
            entity = SkiSessionEntity::class,
            parentColumns = ["id"],
            childColumns = ["sessionId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("sessionId")]
)
data class ActivitySegmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val sessionId: Long,
    val segmentType: String, // RUN | LIFT | IDLE
    val matchedName: String? = null,
    val startedAtMs: Long,
    val endedAtMs: Long? = null,
    val startElevationM: Double,
    val endElevationM: Double,
    val verticalDeltaM: Double = 0.0,
    val distanceM: Double = 0.0,
    val maxSpeedKmh: Float = 0f
)
