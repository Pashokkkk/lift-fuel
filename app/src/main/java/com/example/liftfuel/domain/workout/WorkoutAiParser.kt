package com.example.liftfuel.domain.workout

import com.example.liftfuel.data.local.entity.Exercise

/**
 * Recognises a gym note with an AI model, for writing styles the offline [WorkoutTextParser] doesn't know.
 * Returns the same entries as the offline parser; may throw when the model can't be reached, and the app
 * then falls back to [WorkoutTextParser].
 */
interface WorkoutAiParser {
    suspend fun parse(text: String, exercises: List<Exercise>): List<ParsedEntry>
}
