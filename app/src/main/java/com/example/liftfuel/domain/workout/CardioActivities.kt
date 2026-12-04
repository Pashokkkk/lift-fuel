package com.example.liftfuel.domain.workout

/**
 * MET values of the built-in cardio exercises, from the 2024 Adult Compendium of Physical Activities
 * (pacompendium.com; the code of each value is in the comment). Running and walking also have a speed table:
 * when the user gives the distance, the speed (km/h) picks a more exact value.
 */
object CardioActivities {

    /** [minKmh]: the lowest speed this MET applies to (Compendium speeds converted from mph). */
    data class SpeedMet(val minKmh: Double, val met: Double)

    data class Activity(val met: Double, val bySpeed: List<SpeedMet> = emptyList(), val maxKmh: Double = 0.0)

    /** Cardio exercises the app doesn't know (none yet: custom exercises can't be cardio). Moderate effort. */
    const val DEFAULT_MET = 5.0

    private val RUNNING_BY_SPEED = listOf(
        SpeedMet(0.0, 6.0), // 12010 jog/walk combination
        SpeedMet(6.4, 6.5), // 12028 4–4.2 mph
        SpeedMet(6.9, 7.8), // 12029 4.3–4.8 mph
        SpeedMet(8.0, 8.5), // 12030 5–5.2 mph
        SpeedMet(8.9, 9.0), // 12045 5.5–5.8 mph
        SpeedMet(9.7, 9.3), // 12050 6–6.3 mph
        SpeedMet(10.8, 10.5), // 12060 6.7 mph
        SpeedMet(11.3, 11.0), // 12070 7 mph
        SpeedMet(12.1, 11.8), // 12080 7.5 mph
        SpeedMet(12.9, 12.0), // 12090 8 mph
        SpeedMet(13.8, 12.5), // 12100 8.6 mph
        SpeedMet(14.5, 13.0), // 12110 9 mph
        SpeedMet(15.0, 14.8), // 12115/12120 9.3–10 mph
        SpeedMet(17.7, 16.8), // 12130 11 mph
        SpeedMet(19.3, 18.5), // 12132 12 mph
    )

    private val WALKING_BY_SPEED = listOf(
        SpeedMet(0.0, 2.3), // 17151 under 2 mph
        SpeedMet(3.2, 2.8), // 17152 2–2.4 mph
        SpeedMet(4.0, 3.0), // 17170 2.5 mph
        SpeedMet(4.5, 3.8), // 17190 2.8–3.4 mph
        SpeedMet(5.6, 4.8), // 17200 3.5–3.9 mph, brisk
        SpeedMet(6.4, 5.5), // 17220 4–4.4 mph
        SpeedMet(7.2, 7.0), // 17230 4.5–4.9 mph
    )

    /** Keyed by the English catalog name, like ExerciseNames. */
    val builtIn: Map<String, Activity> = mapOf(
        "Running" to Activity(8.0, RUNNING_BY_SPEED, maxKmh = 25.0), // 12150 running, general
        "Walking" to Activity(4.0, WALKING_BY_SPEED, maxKmh = 9.0), // 17255 walking, self-selected speed
        "Stationary bike" to Activity(6.8), // 01200 bicycling, stationary, general
        "Elliptical" to Activity(5.0), // 02048 elliptical trainer, moderate effort
        "Rowing machine" to Activity(5.0), // 02071 rowing ergometer, under 100 W, moderate effort
        "Stair climber" to Activity(9.3), // 02065 stair treadmill ergometer, general
        "Jump rope" to Activity(11.0), // 02068 rope skipping, general
        "Swimming" to Activity(5.8), // 18240 swimming laps, freestyle, slow, recreational
    )

    /** The MET for this bout: by speed when the distance is known and the speed is believable, otherwise general. */
    fun met(exerciseName: String, minutes: Double, distanceKm: Double?): Double {
        val activity = builtIn[exerciseName] ?: return DEFAULT_MET
        if (activity.bySpeed.isEmpty() || distanceKm == null || distanceKm <= 0.0 || minutes <= 0.0) return activity.met
        val kmh = distanceKm / (minutes / 60.0)
        if (kmh > activity.maxKmh) return activity.met
        return activity.bySpeed.last { kmh >= it.minKmh }.met
    }
}
