package com.wspai.activitylogger

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.metadata.DataOrigin
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import androidx.health.connect.client.units.Length
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

/** One activity this app wrote, as read back from Health Connect. */
data class LoggedActivity(
    val sessionId: String,
    val start: Instant,
    val end: Instant,
    val kind: ActivityKind?,
    val distanceKm: Double?,
)

/** All Health Connect access lives here. */
class HealthRepository(private val context: Context) {

    val permissions: Set<String> = setOf(
        HealthPermission.getReadPermission(ExerciseSessionRecord::class),
        HealthPermission.getWritePermission(ExerciseSessionRecord::class),
        HealthPermission.getReadPermission(DistanceRecord::class),
        HealthPermission.getWritePermission(DistanceRecord::class),
    )

    private val client by lazy { HealthConnectClient.getOrCreate(context) }

    fun sdkStatus(): Int = HealthConnectClient.getSdkStatus(context)

    suspend fun hasAllPermissions(): Boolean =
        client.permissionController.getGrantedPermissions().containsAll(permissions)

    /**
     * Saves one activity that ended now: an exercise session plus one distance record covering
     * the same time. Both are marked as manual entries so other apps can tell they were typed in.
     */
    suspend fun logActivity(kind: ActivityKind, distanceKm: Double, duration: Duration) {
        val end = Instant.now()
        val start = end.minus(duration)
        val zone = ZoneId.systemDefault().rules
        val startOffset = zone.getOffset(start)
        val endOffset = zone.getOffset(end)

        val session = ExerciseSessionRecord(
            startTime = start,
            startZoneOffset = startOffset,
            endTime = end,
            endZoneOffset = endOffset,
            metadata = Metadata.manualEntry(),
            exerciseType = kind.exerciseType,
            title = context.getString(kind.labelRes),
        )
        val distance = DistanceRecord(
            startTime = start,
            startZoneOffset = startOffset,
            endTime = end,
            endZoneOffset = endOffset,
            distance = Length.kilometers(distanceKm),
            metadata = Metadata.manualEntry(),
        )
        client.insertRecords(listOf<Record>(session, distance))
    }

    /** Activities written by this app in the last [days] days, newest first. */
    suspend fun recentActivities(days: Long = 30): List<LoggedActivity> {
        val range = TimeRangeFilter.after(Instant.now().minus(Duration.ofDays(days)))
        val ownData = setOf(DataOrigin(context.packageName))

        val sessions = client.readRecords(
            ReadRecordsRequest(ExerciseSessionRecord::class, range, dataOriginFilter = ownData)
        ).records
        val distances = client.readRecords(
            ReadRecordsRequest(DistanceRecord::class, range, dataOriginFilter = ownData)
        ).records

        return sessions
            .sortedByDescending { it.startTime }
            .map { session ->
                val km = distances
                    .filter { it.startTime == session.startTime && it.endTime == session.endTime }
                    .sumOf { it.distance.inKilometers }
                LoggedActivity(
                    sessionId = session.metadata.id,
                    start = session.startTime,
                    end = session.endTime,
                    kind = ActivityKind.fromExerciseType(session.exerciseType),
                    distanceKm = km.takeIf { it > 0.0 },
                )
            }
    }

    /** Removes the session and the distance this app wrote for the same time span. */
    suspend fun delete(activity: LoggedActivity) {
        client.deleteRecords(
            ExerciseSessionRecord::class,
            recordIdsList = listOf(activity.sessionId),
            clientRecordIdsList = emptyList(),
        )
        // Deleting by time range only ever removes data written by this app.
        client.deleteRecords(DistanceRecord::class, TimeRangeFilter.between(activity.start, activity.end))
    }
}
