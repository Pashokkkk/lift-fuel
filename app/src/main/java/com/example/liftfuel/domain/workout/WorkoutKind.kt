package com.example.liftfuel.domain.workout

import com.example.liftfuel.data.local.entity.MuscleGroup

/** What a logged workout trained; used to name a new session ("Legs", "Back & biceps"). */
enum class WorkoutKind { PUSH, PULL, LEGS, UPPER, FULL_BODY }

private val PUSH_MUSCLES = setOf(MuscleGroup.CHEST, MuscleGroup.SHOULDERS, MuscleGroup.TRICEPS)
private val PULL_MUSCLES = setOf(MuscleGroup.BACK, MuscleGroup.BICEPS)
private val LEG_MUSCLES = setOf(MuscleGroup.QUADS, MuscleGroup.HAMSTRINGS, MuscleGroup.GLUTES, MuscleGroup.CALVES)

/** Core work doesn't change the kind; anything that mixes upper and lower body is full body. */
fun workoutKindOf(primaryMuscles: Collection<MuscleGroup>): WorkoutKind {
    val muscles = primaryMuscles.toSet() - MuscleGroup.CORE
    return when {
        muscles.isEmpty() || MuscleGroup.FULL_BODY in muscles -> WorkoutKind.FULL_BODY
        muscles.all { it in PUSH_MUSCLES } -> WorkoutKind.PUSH
        muscles.all { it in PULL_MUSCLES } -> WorkoutKind.PULL
        muscles.all { it in LEG_MUSCLES } -> WorkoutKind.LEGS
        muscles.all { it in PUSH_MUSCLES || it in PULL_MUSCLES } -> WorkoutKind.UPPER
        else -> WorkoutKind.FULL_BODY
    }
}
