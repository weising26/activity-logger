package com.wspai.activitylogger

import androidx.health.connect.client.records.ExerciseSessionRecord

/** The two kinds of activity the app can log, with a typical pace used when no duration is given. */
enum class ActivityKind(
    val labelRes: Int,
    val exerciseType: Int,
    val typicalSpeedKmh: Double,
) {
    WALK(R.string.walk, ExerciseSessionRecord.EXERCISE_TYPE_WALKING, 5.0),
    RUN(R.string.run, ExerciseSessionRecord.EXERCISE_TYPE_RUNNING, 10.0);

    companion object {
        fun fromExerciseType(type: Int): ActivityKind? = entries.firstOrNull { it.exerciseType == type }
    }
}
