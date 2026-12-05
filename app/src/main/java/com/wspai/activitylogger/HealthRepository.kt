package com.wspai.activitylogger

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.metadata.DataOrigin
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import androidx.health.connect.client.units.Energy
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
    val calories: Double?,
)

/** All Health Connect access lives here. */
class HealthRepository(private val context: Context) {

    val permissions: Set<String> = setOf(
        HealthPermission.getReadPermission(ExerciseSessionRecord::class),
        HealthPermission.getWritePermission(ExerciseSessionRecord::class),
        HealthPermission.getReadPermission(DistanceRecord::class),
        HealthPermission.getWritePermission(DistanceRecord::class),
        HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class),
        HealthPermission.getWritePermission(ActiveCaloriesBurnedRecord::class),
    )

    private val client by lazy { HealthConnectClient.getOrCreate(context) }

    fun sdkStatus(): Int = HealthConnectClient.getSdkStatus(context)

    suspend fun hasAllPermissions(): Boolean =
        client.permissionController.getGrantedPermissions().containsAll(permissions)

    /**
     * Saves one finished activity: an exercise session, one distance record for the same time and,
     * if given, the calories shown by the machine. [end] must not be in the future. Every record is
     * marked as a manual entry so other apps can tell it was typed in.
     */
    suspend fun logActivity(
        kind: ActivityKind,
        distanceKm: Double,
        duration: Duration,
        end: Instant,
        calories: Int?,
    ) {
        require(!end.isAfter(Instant.now())) { "The finish time can't be in the future." }
        val start = end.minus(duration)
        val zone = ZoneId.systemDefault().rules
        val startOffset = zone.getOffset(start)
        val endOffset = zone.getOffset(end)

        val records = mutableListOf<Record>(
            ExerciseSessionRecord(
                startTime = start,
                startZoneOffset = startOffset,
                endTime = end,
                endZoneOffset = endOffset,
                metadata = Metadata.manualEntry(),
                exerciseType = kind.exerciseType,
                title = context.getString(kind.labelRes),
            ),
            DistanceRecord(
                startTime = start,
                startZoneOffset = startOffset,
                endTime = end,
                endZoneOffset = endOffset,
                distance = Length.kilometers(distanceKm),
                metadata = Metadata.manualEntry(),
            ),
        )
        if (calories != null) {
            records += ActiveCaloriesBurnedRecord(
                startTime = start,
                startZoneOffset = startOffset,
                endTime = end,
                endZoneOffset = endOffset,
                energy = Energy.kilocalories(calories.toDouble()),
                metadata = Metadata.manualEntry(),
            )
        }
        client.insertRecords(records)
    }

    /** Activities written by this app in the last [days] days, newest first. */
    suspend fun recentActivities(days: Long = 30): List<LoggedActivity> {
        val range = TimeRangeFilter.after(Instant.now().minus(Duration.ofDays(days)))
        val ownData = setOf(DataOrigin(context.packageName))
        val treadmillWalkTitle = context.getString(R.string.treadmill_walk)

        val sessions = client.readRecords(
            ReadRecordsRequest(ExerciseSessionRecord::class, range, dataOriginFilter = ownData)
        ).records
        val distances = client.readRecords(
            ReadRecordsRequest(DistanceRecord::class, range, dataOriginFilter = ownData)
        ).records
        val calories = client.readRecords(
            ReadRecordsRequest(ActiveCaloriesBurnedRecord::class, range, dataOriginFilter = ownData)
        ).records

        return sessions
            .sortedByDescending { it.startTime }
            .map { session ->
                val sameSpan = { start: Instant, end: Instant ->
                    start == session.startTime && end == session.endTime
                }
                val km = distances.filter { sameSpan(it.startTime, it.endTime) }.sumOf { it.distance.inKilometers }
                val kcal = calories.filter { sameSpan(it.startTime, it.endTime) }.sumOf { it.energy.inKilocalories }
                LoggedActivity(
                    sessionId = session.metadata.id,
                    start = session.startTime,
                    end = session.endTime,
                    kind = ActivityKind.fromSession(session.exerciseType, session.title, treadmillWalkTitle),
                    distanceKm = km.takeIf { it > 0.0 },
                    calories = kcal.takeIf { it > 0.0 },
                )
            }
    }

    /** Removes the session and the distance and calories this app wrote for the same time span. */
    suspend fun delete(activity: LoggedActivity) {
        client.deleteRecords(
            ExerciseSessionRecord::class,
            recordIdsList = listOf(activity.sessionId),
            clientRecordIdsList = emptyList(),
        )
        // Deleting by time range only ever removes data written by this app.
        val span = TimeRangeFilter.between(activity.start, activity.end)
        client.deleteRecords(DistanceRecord::class, span)
        client.deleteRecords(ActiveCaloriesBurnedRecord::class, span)
    }
}
