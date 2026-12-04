package com.example.liftfuel.domain.workout

import com.example.liftfuel.data.local.entity.Exercise

/**
 * Finds the exercise a user meant from a few typed or spoken words ("присід", "жим лежачи",
 * "bench", "pull-ups"). Every alias is a list of word stems; an alias matches when each stem
 * starts one of the words. The longest matching alias wins, so "жим гантелей на похилій"
 * beats the plainer "жим гантелей".
 */
class ExerciseMatcher(exercises: List<Exercise>) {

    private class Alias(val exercise: Exercise, val stems: List<String>) {
        val score: Int = stems.sumOf { it.length }
    }

    private val aliases: List<Alias> = exercises.flatMap { exercise ->
        val names = ExerciseNames.builtIn[exercise.name]
        buildList {
            add(words(exercise.name))
            names?.uk?.let { uk -> add(words(uk).filter { it.length > 2 }.map { it.take(UK_STEM_LENGTH) }) }
            names?.aliases?.forEach { add(it.split(' ')) }
        }.filter { it.isNotEmpty() }.distinct().map { Alias(exercise, it) }
    }

    fun match(typedWords: List<String>): Exercise? {
        val tokens = typedWords.flatMap(::words)
        if (tokens.isEmpty()) return null
        return aliases
            .filter { alias -> alias.stems.all { stem -> tokens.any { it.startsWith(stem) } } }
            .maxWithOrNull(compareBy<Alias> { it.score }.thenByDescending { it.stems.size })
            ?.exercise
    }

    companion object {
        private const val UK_STEM_LENGTH = 5

        /** Lower-case words without apostrophes; hyphens split words ("pull-ups" → pull, ups). */
        fun words(text: String): List<String> =
            text.lowercase()
                .replace(Regex("[ʼ'’`]"), "")
                .split(Regex("[^\\p{L}\\d]+"))
                .filter { it.isNotEmpty() }
    }
}
