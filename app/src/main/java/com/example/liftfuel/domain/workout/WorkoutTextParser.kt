package com.example.liftfuel.domain.workout

import com.example.liftfuel.data.local.entity.Equipment
import com.example.liftfuel.data.local.entity.Exercise

data class ParsedSet(val weightKg: Double, val reps: Int)

/** One exercise from the text with the sets found for it. */
data class ParsedEntry(
    /** The exercise words as typed, e.g. "присід". */
    val words: String,
    /** Null when no exercise matched; the user picks one on the confirmation card. */
    val exercise: Exercise?,
    val sets: List<ParsedSet>,
    /** A weighted exercise was logged with reps only; its sets have weight 0 until the user fixes it. */
    val weightMissing: Boolean = false,
)

/**
 * Turns a gym note into sets, fully offline. One exercise per line (or several in a row,
 * as speech recognition gives them). Understands, in Ukrainian and English:
 *
 * - `присід 80 на 5` — 80 kg × 5 · `bench 60 for 8` · `жим 60кг x 8`
 * - `присід 80 на 5, 5, 4` — three sets at 80 kg · `80x5, 85x3, 90x1` — a set each
 * - `присід 80 на 5 3 підходи`, `80 на 5 x3`, `80x5x3` — the same set three times
 * - `жим 3x8 60`, `3x8 по 60`, `3 sets of 8 at 60` — sets × reps plus a weight
 * - `підтягування 3 по 10`, `віджимання 20, 15` — bodyweight
 * - `62,5` and `62.5` both work; `кг`, `kg`, `повторів`, `reps`, `підходи`, `sets` are optional.
 */
class WorkoutTextParser(private val matcher: ExerciseMatcher) {

    fun parse(text: String): List<ParsedEntry> =
        normalize(text)
            .split(';', '\n')
            .flatMap { chunk -> parseChunk(chunk) }

    // ---- Tokens ----

    /** What a number was marked with: "80кг", "5 повторів", "3 підходи". */
    private enum class Mark { KG, REPS, SETS }

    /** How the exercise is loaded; decides what an unmarked "5x5" means. */
    private enum class Load { BODYWEIGHT, BARBELL, OTHER }

    private data class Num(val value: Double, val unit: Mark?) {
        val asCount: Int? get() = value.takeIf { it % 1.0 == 0.0 && it >= 1 }?.toInt()
    }

    private sealed interface Tok
    private data class Nums(val values: List<Num>) : Tok
    private enum class Kw : Tok { FOR, AT, PO, SEP }
    private data class Word(val text: String) : Tok

    private class Entry {
        val words = mutableListOf<String>()
        val numeric = mutableListOf<Tok>()
        val hasNumbers: Boolean get() = numeric.any { it is Nums }
    }

    private fun parseChunk(chunk: String): List<ParsedEntry> {
        val entries = mutableListOf<Entry>()
        var current = Entry()
        for (token in tokenize(chunk)) {
            when (token) {
                is Word -> {
                    if (current.hasNumbers && current.words.isNotEmpty()) {
                        entries += current
                        current = Entry()
                    }
                    current.words += token.text
                }
                else -> current.numeric += token
            }
        }
        entries += current

        val result = mutableListOf<ParsedEntry>()
        for (entry in entries) {
            if (entry.words.isEmpty() && !entry.hasNumbers) continue
            val exercise = matcher.match(entry.words)
            val words = entry.words.joinToString(" ")
            // Stray words after the last numbers ("… з паузою") are not a new exercise.
            if (!entry.hasNumbers && exercise == null && result.isNotEmpty()) {
                val previous = result.removeAt(result.lastIndex)
                result += previous.copy(words = (previous.words + " " + words).trim())
                continue
            }
            val load = when (exercise?.equipment) {
                Equipment.BODYWEIGHT -> Load.BODYWEIGHT
                Equipment.BARBELL -> Load.BARBELL
                else -> Load.OTHER
            }
            val (sets, weightMissing) = interpret(entry.numeric, load)
            result += ParsedEntry(words, exercise, sets, weightMissing)
        }
        return result
    }

    private fun tokenize(chunk: String): List<Tok> =
        TOKEN.findAll(chunk).mapNotNull { match ->
            val text = match.value
            when {
                text[0].isDigit() -> Nums(text.split('x').map(::parseNum))
                text == "," || text == "+" -> Kw.SEP
                text == "@" -> Kw.AT
                text in FOR_WORDS -> Kw.FOR
                text in AT_WORDS -> Kw.AT
                text in PO_WORDS -> Kw.PO
                text in SEP_WORDS -> Kw.SEP
                text in IGNORED_WORDS || text.length == 1 -> null
                else -> Word(text)
            }
        }.toList()

    private fun parseNum(text: String): Num {
        val unit = when {
            text.endsWith("kg") -> Mark.KG
            text.endsWith("r") -> Mark.REPS
            text.endsWith("s") -> Mark.SETS
            else -> null
        }
        return Num(text.trimEnd('k', 'g', 'r', 's').toDouble(), unit)
    }

    // ---- Meaning of the numbers ----

    private fun interpret(tokens: List<Tok>, load: Load): Pair<List<ParsedSet>, Boolean> {
        val bodyweight = load == Load.BODYWEIGHT
        val segments = mutableListOf(mutableListOf<Tok>())
        tokens.forEach { if (it == Kw.SEP) segments += mutableListOf<Tok>() else segments.last() += it }

        val sets = mutableListOf<ParsedSet>()
        var weightMissing = false
        var currentWeight: Double? = if (bodyweight) 0.0 else null

        for (segment in segments) {
            if (segment.none { it is Nums }) continue
            val result = interpretSegment(segment, load, currentWeight)
            // ", 3 підходи" after a set: repeat that set.
            val repeatLast = result.repeatLast
            if (repeatLast != null && sets.isNotEmpty()) repeat(repeatLast.coerceAtMost(MAX_SETS) - 1) { sets += sets.last() }
            sets += result.sets
            weightMissing = weightMissing || result.weightMissing
            if (result.weight != null) currentWeight = result.weight
        }
        return sets.filter { it.reps in 1..MAX_REPS && it.weightKg in 0.0..MAX_WEIGHT_KG } to weightMissing
    }

    private class SegmentResult(
        val sets: List<ParsedSet>,
        val weight: Double?,
        val weightMissing: Boolean,
        /** The segment was only a set count, e.g. "3 підходи". */
        val repeatLast: Int? = null,
    )

    private fun interpretSegment(segment: List<Tok>, load: Load, currentWeight: Double?): SegmentResult {
        val bodyweight = load == Load.BODYWEIGHT
        var weight: Double? = null
        var reps: Int? = null
        var setCount: Int? = null
        val pairs = mutableListOf<ParsedSet>()
        var loose: Pair<Num, Num>? = null
        val plain = mutableListOf<Num>()

        var i = 0
        while (i < segment.size) {
            val token = segment[i]
            val next = segment.getOrNull(i + 1) as? Nums
            when (token) {
                Kw.FOR -> {
                    // "80 на 5": the number before is the weight, the one after the reps.
                    val before = plain.removeLastOrNull()?.value ?: weight
                    if (before != null && next != null) {
                        val count = next.values.getOrNull(1)?.asCount ?: 1
                        next.values[0].asCount?.let { r -> repeat(count) { pairs += ParsedSet(before, r) } }
                        i++
                    }
                }
                Kw.AT -> if (next != null) {
                    weight = next.values[0].value
                    i++
                }
                Kw.PO -> if (next != null) {
                    // "3 по 10" = 3 sets of 10; "3 рази по 10" too; "3x10 по 60" = at 60 kg.
                    val before = plain.removeLastOrNull()?.asCount
                    if (before != null) {
                        setCount = before
                    } else if (reps != null && setCount == null && loose == null) {
                        setCount = reps
                        reps = null
                    }
                    val n = next.values[0]
                    if (n.unit == Mark.KG || reps != null || loose != null) weight = n.value else reps = n.asCount
                    i++
                }
                Kw.SEP, is Word -> {}
                is Nums -> {
                    val v = token.values
                    when (v.size) {
                        1 -> when (v[0].unit) {
                            Mark.KG -> weight = v[0].value
                            Mark.REPS -> reps = v[0].asCount
                            Mark.SETS -> setCount = v[0].asCount
                            null -> plain += v[0]
                        }
                        2 -> {
                            val (a, b) = v
                            when {
                                a.unit == Mark.KG -> b.asCount?.let { pairs += ParsedSet(a.value, it) }
                                b.unit == Mark.KG -> a.asCount?.let { pairs += ParsedSet(b.value, it) }
                                a.unit == Mark.SETS || b.unit == Mark.REPS -> {
                                    setCount = a.asCount
                                    reps = b.asCount
                                }
                                else -> loose = a to b
                            }
                        }
                        else -> {
                            val (a, b, c) = v
                            val setsFirst = a.unit != Mark.KG && (c.unit == Mark.KG || (a.value <= 10 && c.value > 20))
                            if (setsFirst) {
                                setCount = a.asCount
                                reps = b.asCount
                                weight = c.value
                            } else {
                                val r = b.asCount
                                if (r != null) repeat(c.asCount ?: 1) { pairs += ParsedSet(a.value, r) }
                            }
                        }
                    }
                }
            }
            i++
        }

        // "AxB" without units: sets × reps when a weight is given elsewhere, for bodyweight
        // exercises and for a barbell below the empty bar ("присід 5x5"); otherwise weight × reps.
        loose?.let { (a, b) ->
            if (weight != null || plain.isNotEmpty() || bodyweight || (load == Load.BARBELL && a.value < EMPTY_BAR_KG)) {
                setCount = setCount ?: a.asCount
                reps = b.asCount
                if (weight == null && !bodyweight && plain.isNotEmpty()) weight = plain.removeAt(0).value
            } else {
                b.asCount?.let { pairs += ParsedSet(a.value, it) }
            }
        }

        if (pairs.isEmpty() && reps == null && weight == null && plain.isEmpty() && loose == null && setCount != null) {
            return SegmentResult(emptyList(), null, weightMissing = false, repeatLast = setCount)
        }

        if (pairs.isNotEmpty()) {
            val result = if (pairs.size == 1 && setCount != null) List(setCount!!.coerceAtMost(MAX_SETS)) { pairs[0] } else pairs
            return SegmentResult(result, result.last().weightKg, weightMissing = false)
        }

        // Loose numbers: "80 5" (weight, reps), "80 5 5 4", bodyweight "10 8 6", a lone "5".
        val extraReps = mutableListOf<Int>()
        if (reps == null && plain.isNotEmpty()) {
            val knownWeight = weight ?: currentWeight
            if (knownWeight != null || bodyweight) {
                plain.mapNotNullTo(extraReps) { it.asCount }
            } else if (plain.size == 1) {
                val n = plain[0]
                if (n.asCount != null && n.value <= LONE_NUMBER_MAX_REPS) extraReps += n.asCount!! else weight = n.value
            } else {
                weight = plain[0].value
                plain.drop(1).mapNotNullTo(extraReps) { it.asCount }
            }
        } else if (reps != null && weight == null && plain.isNotEmpty() && !bodyweight) {
            weight = plain[0].value
        }

        val repsList = if (reps != null) List((setCount ?: 1).coerceAtMost(MAX_SETS)) { reps!! } else extraReps
        if (repsList.isEmpty()) return SegmentResult(emptyList(), weight, weightMissing = false)

        val setWeight = weight ?: currentWeight ?: if (bodyweight) 0.0 else null
        return SegmentResult(
            sets = repsList.map { ParsedSet(setWeight ?: 0.0, it) },
            weight = setWeight,
            weightMissing = setWeight == null,
        )
    }

    companion object {
        const val MAX_REPS = 100
        const val MAX_WEIGHT_KG = 500.0
        const val MAX_SETS = 20

        /** A lone number up to this is read as reps ("присід 5"), above it as a weight. */
        private const val LONE_NUMBER_MAX_REPS = 30
        private const val EMPTY_BAR_KG = 20.0

        private val FOR_WORDS = setOf("на", "for")
        private val AT_WORDS = setOf("з", "із", "зі", "at", "with")
        private val PO_WORDS = setOf("по", "of")
        private val SEP_WORDS = setOf("і", "та", "й", "and", "then", "потім", "ще")
        private val IGNORED_WORDS = setOf(
            "кг", "kg", "x", "х", "раз", "рази", "разів", "повтори", "повторів", "повторень", "reps", "rep",
            "підходи", "підходів", "підхід", "sets", "set", "в", "у", "до", "для", "the", "a", "робочих", "робочі",
        )

        private val TOKEN = Regex("""\d+(?:\.\d+)?(?:kg|r|s)?(?:x\d+(?:\.\d+)?(?:kg|r|s)?)*|\p{L}+|[,+@]""")

        /** Lower-case, one spelling for units, "x" between numbers and "." as the decimal point. */
        fun normalize(text: String): String {
            var s = text.lowercase().replace(Regex("[ʼ'’`]"), "")
            // A full stop ends an exercise (speech recognition adds them), unless it's a decimal point.
            s = s.replace(Regex("""(?<!\d)\.|\.(?!\d)"""), ";")
            // Decimal comma: "62,5" → "62.5", but "5,5,4" stays a list of sets.
            s = s.replace(Regex("""(?<![\d,])(\d+),(\d{1,2})(?![\d,])"""), "$1.$2")
            s = s.replace(Regex("""(\d)\s*(кілограм\p{L}*|кіло|кг|kgs|kg)(?!\p{L})"""), "$1kg")
            s = s.replace(Regex("""(\d)\s*(повторен\p{L}*|повтор\p{L}*|разів|рази|раз|reps|rep)(?!\p{L})"""), "$1r")
            s = s.replace(Regex("""(\d)\s*(підход\p{L}*|підхід|серій|серії|серія|sets|set)(?!\p{L})"""), "$1s")
            s = s.replace(Regex("""(\d(?:kg|r|s)?)\s*[xх×*]\s*(?=\d)"""), "$1x")
            return s
        }
    }
}
