package com.example.liftfuel.data.seed

import com.example.liftfuel.data.local.entity.Equipment
import com.example.liftfuel.data.local.entity.isCardio
import com.example.liftfuel.domain.workout.CardioActivities
import com.example.liftfuel.domain.workout.ExerciseNames
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogSeedTest {

    private val exercises = TestCatalog.exercises

    @Test
    fun exerciseNamesAreUnique() {
        assertTrue(exercises.size >= 40)
        assertEquals(exercises.size, exercises.map { it.name.lowercase() }.toSet().size)
    }

    @Test
    fun onlyBodyweightExercisesHaveNoWeightIncrement() {
        exercises.forEach { exercise ->
            val noWeight = exercise.equipment == Equipment.BODYWEIGHT || exercise.isCardio
            assertEquals(exercise.name, noWeight, exercise.weightIncrementKg == 0.0)
            assertFalse(exercise.name, exercise.primaryMuscle in exercise.secondaryMuscles)
            assertFalse(exercise.instructions.isNullOrBlank())
        }
    }

    @Test
    fun everyCardioExerciseHasAMetAndUkrainianName() {
        val cardio = exercises.filter { it.isCardio }
        assertEquals(8, cardio.size)
        cardio.forEach { exercise ->
            assertTrue(exercise.name, exercise.name in CardioActivities.builtIn)
            assertTrue(exercise.name, ExerciseNames.ukrainian(exercise.name) != null)
        }
        assertEquals(cardio.map { it.name }.toSet(), CardioActivities.builtIn.keys)
        // Every built-in exercise has a Ukrainian name.
        exercises.forEach { assertTrue(it.name, ExerciseNames.ukrainian(it.name) != null) }
    }

    @Test
    fun templatesUseKnownExercisesAndSensiblePlans() {
        val names = exercises.map { it.name }.toSet()
        assertEquals(7, TemplateSeed.templates.size)
        TemplateSeed.templates.forEach { template ->
            assertTrue(template.name, template.items.isNotEmpty())
            template.items.forEach { item ->
                val where = "${template.name} / ${item.exerciseName}"
                assertTrue("$where: unknown exercise", item.exerciseName in names)
                assertTrue(where, item.sets in 1..5)
                assertTrue(where, item.repMin in 1..item.repMax)
                assertTrue(where, item.restSeconds in 30..300)
            }
        }
    }

    @Test
    fun defaultRemindersStartSwitchedOff() {
        val reminders = ReminderSeed.defaults(userId = 5)
        assertEquals(3, reminders.size)
        assertTrue(reminders.all { it.userId == 5L })
        assertTrue(reminders.none { it.enabled })
        assertTrue(reminders.all { it.days.isNotEmpty() })
    }
}
