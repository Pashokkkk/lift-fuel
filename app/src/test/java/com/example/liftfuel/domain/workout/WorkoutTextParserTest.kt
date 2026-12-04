package com.example.liftfuel.domain.workout

import com.example.liftfuel.data.seed.TestCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkoutTextParserTest {

    private val matcher = ExerciseMatcher(TestCatalog.exercises)
    private val parser = WorkoutTextParser(matcher)

    private fun sets(vararg pairs: Pair<Number, Int>) = pairs.map { (w, r) -> ParsedSet(w.toDouble(), r) }

    private fun single(text: String): ParsedEntry {
        val entries = parser.parse(text)
        assertEquals("entries for \"$text\": $entries", 1, entries.size)
        return entries[0]
    }

    private fun exerciseOf(text: String): String? = matcher.match(ExerciseMatcher.words(text))?.name

    @Test
    fun matchesUkrainianAndEnglishNames() {
        assertEquals("Back squat", exerciseOf("присід"))
        assertEquals("Back squat", exerciseOf("Присідання зі штангою"))
        assertEquals("Barbell bench press", exerciseOf("жим лежачи"))
        assertEquals("Dumbbell bench press", exerciseOf("жим гантелей лежачи"))
        assertEquals("Incline dumbbell press", exerciseOf("жим гантелей на похилій лаві"))
        assertEquals("Close-grip bench press", exerciseOf("жим лежачи вузьким хватом"))
        assertEquals("Leg press", exerciseOf("жим ногами в тренажері"))
        assertEquals("Deadlift", exerciseOf("станова"))
        assertEquals("Romanian deadlift", exerciseOf("румунська тяга"))
        assertEquals("Pull-up", exerciseOf("підтягування"))
        assertEquals("Chin-up", exerciseOf("підтягування зворотним хватом"))
        assertEquals("Lateral raise", exerciseOf("махи в сторони"))
        assertEquals("Kettlebell swing", exerciseOf("махи гирею"))
        assertEquals("Dumbbell curl", exerciseOf("біцепс з гантелями"))
        assertEquals("Romanian deadlift", exerciseOf("Romanian deadlift"))
        assertEquals("Front squat", exerciseOf("front squat"))
        assertEquals("Pull-up", exerciseOf("pull-ups"))
        assertEquals("Seated leg curl", exerciseOf("seated leg curl"))
        assertNull(exerciseOf("тяга"))
        assertNull(exerciseOf("йога"))
    }

    @Test
    fun weightOnReps() {
        val entry = single("Присід 80 на 3")
        assertEquals("Back squat", entry.exercise?.name)
        assertEquals(sets(80 to 3), entry.sets)
        assertFalse(entry.weightMissing)

        assertEquals(sets(60 to 8), single("bench 60 for 8").sets)
        assertEquals(sets(60 to 8), single("жим лежачи 60кг x 8").sets)
        assertEquals(sets(62.5 to 8), single("жим лежачи 62,5 на 8").sets)
        assertEquals(sets(62.5 to 8), single("bench 62.5kg 8 reps").sets)
    }

    @Test
    fun severalSetsInOneLine() {
        assertEquals(sets(80 to 5, 80 to 5, 80 to 4), single("присід 80 на 5, 5, 4").sets)
        assertEquals(sets(80 to 5, 80 to 5, 80 to 4), single("присід 80 на 5,5,4").sets)
        assertEquals(sets(80 to 5, 85 to 3, 90 to 1), single("присід 80x5, 85x3, 90x1").sets)
        assertEquals(sets(60 to 10, 80 to 5), single("присід 60 на 10, 80 на 5").sets)
    }

    @Test
    fun repeatedSets() {
        val three = sets(80 to 5, 80 to 5, 80 to 5)
        assertEquals(three, single("присід 80 на 5 3 підходи").sets)
        assertEquals(three, single("присід 80 на 5 x3").sets)
        assertEquals(three, single("присід 80х5х3").sets)
        assertEquals(three, single("squat 3x5x80").sets)
        assertEquals(three, single("присід 3x5 80").sets)
        assertEquals(three, single("присід 3x5 по 80").sets)
        assertEquals(three, single("squat 3 sets of 5 at 80").sets)
        assertEquals(three, single("присід 3 підходи по 5 з 80 кг").sets)
        assertEquals(three, single("присід 80 на 5, 3 підходи").sets)
        assertEquals(three, single("тяга верхнього блоку 80 кг 5 повторів 3 підходи").sets)
        // Small dumbbell weights stay weights: 8 kg × 12, three times.
        assertEquals(sets(8 to 12, 8 to 12, 8 to 12), single("махи 8x12x3").sets)
    }

    @Test
    fun bodyweightExercises() {
        assertEquals(sets(0 to 10, 0 to 10, 0 to 10), single("підтягування 3 по 10").sets)
        assertEquals(sets(0 to 10, 0 to 10, 0 to 10), single("підтягування 3 рази по 10").sets)
        assertEquals(sets(0 to 15, 0 to 15, 0 to 15), single("віджимання 3x15").sets)
        assertEquals(sets(0 to 20, 0 to 15, 0 to 12), single("віджимання 20, 15, 12").sets)
        assertEquals(sets(0 to 10, 0 to 8, 0 to 6), single("pull-ups 10 8 6").sets)
        // Extra weight on a belt.
        assertEquals(sets(10 to 5, 10 to 5), single("підтягування з 10 кг 2x5").sets)
    }

    @Test
    fun missingWeightIsFlagged() {
        val entry = single("присід 5x5")
        assertEquals(5, entry.sets.size)
        assertTrue(entry.sets.all { it.reps == 5 && it.weightKg == 0.0 })
        assertTrue(entry.weightMissing)

        assertTrue(single("жим лежачи 8").weightMissing)
        // A lone big number is a weight with no reps yet.
        assertTrue(single("присід 80").sets.isEmpty())
    }

    @Test
    fun severalExercisesFromLinesOrSpeech() {
        val lines = parser.parse("присід 80 на 5\nжим лежачи 60 на 8; тяга верхнього блоку 50 на 10")
        assertEquals(listOf("Back squat", "Barbell bench press", "Lat pulldown"), lines.map { it.exercise?.name })

        val spoken = parser.parse("Присідання 80 на 5 жим лежачи 60 на 8. Підтягування 3 по 10")
        assertEquals(listOf("Back squat", "Barbell bench press", "Pull-up"), spoken.map { it.exercise?.name })
        assertEquals(sets(60 to 8), spoken[1].sets)
        assertEquals(3, spoken[2].sets.size)
    }

    @Test
    fun wordsBetweenNumbersBelongToTheExercise() {
        val entry = single("жим на похилій 60 на 8")
        assertEquals("Incline barbell bench press", entry.exercise?.name)
        assertEquals(sets(60 to 8), entry.sets)
        // A trailing remark doesn't become a new exercise.
        val remark = single("присід 100 на 3 з паузою")
        assertEquals(sets(100 to 3), remark.sets)
        assertTrue(remark.words.contains("паузою"))
    }

    @Test
    fun unknownExerciseKeepsItsSets() {
        val entry = single("йога 30 на 1")
        assertNull(entry.exercise)
        assertEquals("йога", entry.words)
        assertEquals(sets(30 to 1), entry.sets)
    }

    @Test
    fun nonsenseIsIgnored() {
        assertTrue(parser.parse("").isEmpty())
        assertTrue(parser.parse("  \n ; ").isEmpty())
        // 900 kg and 500 reps are not real sets.
        assertTrue(single("присід 900 на 5").sets.isEmpty())
        assertTrue(single("присід 80 на 500").sets.isEmpty())
    }

    @Test
    fun listOfWeightsWithListOfReps() {
        // The phrase from the 4.12 test on the emulator.
        val pullUps = single("pull ups with weight 3 sets by 15,20,25 kg 10,8,6 reps")
        assertEquals("Pull-up", pullUps.exercise?.name)
        assertEquals(sets(15 to 10, 20 to 8, 25 to 6), pullUps.sets)
        assertFalse(pullUps.weightMissing)

        // Speech recognition often leaves out the commas.
        assertEquals(sets(15 to 10, 20 to 8, 25 to 6), single("pull ups with weight 3 sets by 15 20 25 kg 10 8 6 reps").sets)
        assertEquals(sets(15 to 10, 20 to 8, 25 to 6), single("підтягування з вагою 3 підходи 15, 20, 25 кг на 10, 8, 6 повторів").sets)
        assertEquals(sets(15 to 10, 20 to 8, 25 to 6), single("Підтягування з обтяженням 15, 20, 25 на 10, 8, 6").sets)
        assertEquals(sets(60 to 10, 70 to 8, 80 to 6), single("жим лежачи 10, 8, 6 повторів з 60, 70, 80 кг").sets)
        // One weight for all reps, or one reps value for all weights.
        assertEquals(sets(60 to 10, 60 to 8, 60 to 6), single("жим лежачи 60 кг 10, 8, 6").sets)
        assertEquals(sets(60 to 10, 70 to 10, 80 to 10), single("bench 60, 70, 80 kg for 10").sets)
    }

    @Test
    fun withWeightAndByDoNotBreakOtherPhrases() {
        assertEquals(sets(15 to 10, 15 to 10, 15 to 10), single("pull ups with weight 15 kg 3 by 10").sets)
        assertEquals(sets(20 to 8, 20 to 8, 20 to 8), single("weighted pull-ups 3 sets of 8 at 20").sets)
        assertEquals(sets(0 to 10, 0 to 10, 0 to 10), single("pull-ups 3 sets by 10 reps").sets)
        assertEquals(sets(80 to 5, 80 to 5, 80 to 4), single("присід 80 на 5, 5, 4").sets)
    }
}
