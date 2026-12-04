package com.example.liftfuel.domain.workout

import com.example.liftfuel.data.local.entity.Equipment
import com.example.liftfuel.data.local.entity.Exercise
import com.example.liftfuel.data.local.entity.isCardio

/** A strength set (weight × reps), or for cardio one bout: [durationMin] and maybe [distanceKm], weight and reps 0. */
data class ParsedSet(
    val weightKg: Double,
    val reps: Int,
    val durationMin: Double? = null,
    val distanceKm: Double? = null,
) {
    val isCardio: Boolean get() = durationMin != null || distanceKm != null

    companion object {
        fun cardio(durationMin: Double?, distanceKm: Double?) = ParsedSet(0.0, 0, durationMin, distanceKm)
    }
}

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
 * - `pull ups with weight 3 sets by 15, 20, 25 kg 10, 8, 6 reps`, `15, 20, 25 кг на 10, 8, 6` —
 *   a list of weights and a list of reps, paired in order (one weight or one reps value applies to all)
 * - `62,5` and `62.5` both work; `кг`, `kg`, `повторів`, `reps`, `підходи`, `sets` are optional.
 * - cardio: `40 minutes running`, `біг 5 км за 30 хв`, `run 3 miles 30 min`, `велотренажер 20`, `гребля 2000 м 9:30`, `ходьба 1 година` —
 *   minutes (a bare number is minutes) and an optional distance, in one bout.
 */
class WorkoutTextParser(private val matcher: ExerciseMatcher) {

    fun parse(text: String): List<ParsedEntry> =
        normalize(text)
            .split(';', '\n')
            .flatMap { chunk -> parseChunk(chunk) }

    // ---- Tokens ----

    /** What a number was marked with: "80кг", "5 повторів", "3 підходи", "30 хв", "5 км". */
    private enum class Mark { KG, REPS, SETS, MIN, KM }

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
        val hasTimeOrDistance: Boolean
            get() = numeric.any { tok -> tok is Nums && tok.values.any { it.unit == Mark.MIN || it.unit == Mark.KM } }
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
            // Stray words after the last numbers ("… з паузою", "біг 30 хв incline") are not a new exercise.
            val afterCardio = result.lastOrNull()?.exercise?.isCardio == true && entry.words.all(::isCardioNote)
            if (!entry.hasNumbers && (exercise == null || afterCardio) && result.isNotEmpty()) {
                val previous = result.removeAt(result.lastIndex)
                result += previous.copy(words = (previous.words + " " + words).trim())
                continue
            }
            // Cardio, or numbers in minutes / km with words the catalog doesn't know ("плавання в морі 30 хв").
            if (exercise?.isCardio == true || (exercise == null && entry.hasTimeOrDistance)) {
                result += ParsedEntry(words, exercise, interpretCardio(entry.numeric))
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

    /** "incline", "інтервали", "легким темпом": how the cardio went, not another exercise. */
    private fun isCardioNote(word: String): Boolean = CARDIO_NOTES.any { word.startsWith(it) }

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
        val number = NUMBER_PART.find(text)!!.value
        val value = number.toDouble()
        return when (text.removePrefix(number)) {
            "kg" -> Num(value, Mark.KG)
            "r" -> Num(value, Mark.REPS)
            "s" -> Num(value, Mark.SETS)
            "min" -> Num(value, Mark.MIN)
            "h" -> Num(value * 60, Mark.MIN)
            "km" -> Num(value, Mark.KM)
            // "2000 м" is metres; "30 м" is more likely minutes than 30 metres of cardio.
            "mt" -> if (value >= MIN_METRES) Num(value / 1000, Mark.KM) else Num(value, Mark.MIN)
            else -> Num(value, null)
        }
    }

    // ---- Cardio ----

    /**
     * One bout: minutes and distance from marked numbers ("30 хв", "1 год", "5 км", "2000 м"); a bare number is
     * minutes, a second one kilometres. Several bouts of the same exercise in one line add up.
     */
    private fun interpretCardio(tokens: List<Tok>): List<ParsedSet> {
        var minutes: Double? = null
        var km: Double? = null
        val plain = mutableListOf<Double>()
        // "3x10 хв" (intervals) is 30 minutes.
        val numbers = tokens.filterIsInstance<Nums>().flatMap { nums ->
            val marked = nums.values.filter { it.unit == Mark.MIN || it.unit == Mark.KM }
            if (nums.values.size == 2 && marked.size == 1) {
                val count = nums.values.first { it !== marked[0] }.asCount ?: 1
                listOf(marked[0].copy(value = marked[0].value * count.coerceAtMost(MAX_SETS)))
            } else {
                nums.values
            }
        }
        for (n in numbers) {
            when (n.unit) {
                Mark.MIN -> minutes = (minutes ?: 0.0) + n.value
                Mark.KM -> km = (km ?: 0.0) + n.value
                null -> plain += n.value
                else -> Unit
            }
        }
        if (minutes == null && plain.isNotEmpty()) minutes = plain.removeAt(0)
        if (km == null && plain.isNotEmpty()) km = plain.removeAt(0)
        val time = minutes?.takeIf { it > 0.0 && it <= MAX_CARDIO_MINUTES }
        val distance = km?.takeIf { it > 0.0 && it <= MAX_DISTANCE_KM }
        return if (time == null && distance == null) emptyList() else listOf(ParsedSet.cardio(time, distance))
    }

    // ---- Meaning of the numbers ----

    private fun interpret(tokens: List<Tok>, load: Load): Pair<List<ParsedSet>, Boolean> {
        pairedLists(tokens)?.let { return it to false }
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

    /**
     * "15, 20, 25 kg 10, 8, 6 reps" / "10, 8, 6 повторів з 15, 20, 25 кг": two runs of numbers, one of them
     * weights and the other reps, paired in order. A run is weights when it has "kg" or follows "з/at/with",
     * reps when it has "reps" or follows "на/for/по/of"; the other run gets the other role.
     * Null when the numbers don't look like that, so the usual rules apply.
     */
    private fun pairedLists(tokens: List<Tok>): List<ParsedSet>? {
        class Run(val after: Kw?) {
            val nums = mutableListOf<Num>()
        }
        val runs = mutableListOf<Run>()
        var open: Run? = null
        var lastKeyword: Kw? = null
        for (token in tokens) {
            when (token) {
                is Nums -> {
                    if (token.values.size != 1) return null // "80x5" style
                    val n = token.values[0]
                    if (n.unit == Mark.MIN || n.unit == Mark.KM) return null
                    if (n.unit == Mark.SETS) {
                        open = null
                        lastKeyword = null
                        continue
                    }
                    val run = open ?: Run(lastKeyword).also { runs += it }
                    run.nums += n
                    // "25 kg" or "6 reps" ends its run: the next number starts the other list.
                    open = if (n.unit == null) run else null
                    lastKeyword = null
                }
                Kw.SEP -> Unit
                is Kw -> {
                    open = null
                    lastKeyword = token
                }
                is Word -> {
                    open = null
                    lastKeyword = null
                }
            }
        }
        if (runs.size != 2 || runs.none { it.nums.size >= 2 }) return null

        /** true = weights, false = reps, null = can't tell. */
        fun role(run: Run): Boolean? = when {
            run.nums.any { it.unit == Mark.KG } -> true
            run.nums.any { it.unit == Mark.REPS } -> false
            run.after == Kw.AT -> true
            run.after == Kw.FOR || run.after == Kw.PO -> false
            else -> null
        }
        val (first, second) = runs
        val firstIsWeights = role(first) ?: role(second)?.not() ?: return null
        val secondIsWeights = role(second) ?: !firstIsWeights
        if (firstIsWeights == secondIsWeights) return null
        val weights = (if (firstIsWeights) first else second).nums.map { it.value }
        val reps = (if (firstIsWeights) second else first).nums.map { it.asCount ?: return null }
        val sets = when {
            weights.size == reps.size -> weights.zip(reps) { w, r -> ParsedSet(w, r) }
            weights.size == 1 -> reps.map { ParsedSet(weights[0], it) }
            reps.size == 1 -> weights.map { ParsedSet(it, reps[0]) }
            else -> return null
        }
        return sets.filter { it.reps in 1..MAX_REPS && it.weightKg in 0.0..MAX_WEIGHT_KG }.ifEmpty { null }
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
                // "з 60", "at 60" is a weight; "with weight 3 sets" is not.
                Kw.AT -> if (next != null && next.values[0].unit != Mark.SETS && next.values[0].unit != Mark.REPS) {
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
                    if (v.size > 1 && v.any { it.unit == Mark.MIN || it.unit == Mark.KM }) {
                        i++
                        continue
                    }
                    when (v.size) {
                        1 -> when (v[0].unit) {
                            Mark.KG -> weight = v[0].value
                            Mark.REPS -> reps = v[0].asCount
                            Mark.SETS -> setCount = v[0].asCount
                            Mark.MIN, Mark.KM -> Unit // time or distance on a strength exercise: not a set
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
        const val MAX_CARDIO_MINUTES = 600.0
        const val MAX_DISTANCE_KM = 300.0

        private val CARDIO_NOTES = listOf(
            "incline", "uphill", "interval", "easy", "slow", "fast", "pace", "steady",
            "нахил", "похил", "гор", "інтервал", "легк", "повільн", "швидк", "темп", "спокійн",
        )

        private const val KM_PER_MILE = 1.609344

        /** "2000 м" and more is metres, less is minutes. */
        private const val MIN_METRES = 100.0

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
            "by", "each", "кожен", "кожний", "in", "за", "протягом", "впродовж", "within", "about", "близько", "приблизно",
        )

        private const val UNIT = "(?:kg|km|min|mt|h|r|s)"
        private val TOKEN = Regex("""\d+(?:\.\d+)?$UNIT?(?:x\d+(?:\.\d+)?$UNIT?)*|\p{L}+|[,+@]""")
        private val NUMBER_PART = Regex("""^\d+(?:\.\d+)?""")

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
            // Cardio: "25:30" (min:sec) and "1:05:00" (h:min:sec) are minutes, then time and distance units.
            s = s.replace(Regex("""(?<![\d:])(\d{1,2}):(\d{2})(?::(\d{2}))?(?![\d:])""")) { m ->
                val (a, b, c) = m.destructured
                val minutes = if (c.isEmpty()) a.toInt() + b.toInt() / 60.0 else a.toInt() * 60 + b.toInt() + c.toInt() / 60.0
                (Math.round(minutes * 10) / 10.0).toString().removeSuffix(".0") + "min"
            }
            s = s.replace(Regex("""(?<!\p{L})(?:пів\s*години|півгодини|half\s+an\s+hour)(?!\p{L})"""), " 30min ")
            s = s.replace(Regex("""(\d)\s*(хвилин\p{L}*|хвилина|хвилини|хв|minutes|minute|mins|min)(?!\p{L})"""), "$1min")
            s = s.replace(Regex("""(\d)\s*(годин\p{L}*|година|години|год|hours|hour|hrs|hr|h)(?!\p{L})"""), "$1h")
            s = s.replace(Regex("""(?<!\p{L})(?:годину|an\s+hour|one\s+hour)(?!\p{L})"""), " 1h ")
            // Miles become kilometres: "3 miles" → "4.83km".
            s = s.replace(Regex("""(\d+(?:\.\d+)?)\s*(miles|mile|mi|миль|милі|миля)(?!\p{L})""")) { m ->
                (Math.round(m.groupValues[1].toDouble() * KM_PER_MILE * 100) / 100.0).toString().removeSuffix(".0") + "km"
            }
            s = s.replace(Regex("""(\d)\s*(кілометр\p{L}*|км|kilometers|kilometres|kilometer|kilometre|km|k)(?!\p{L})"""), "$1km")
            s = s.replace(Regex("""(\d)\s*(метр\p{L}*|м|meters|metres|meter|metre|m)(?!\p{L})"""), "$1mt")
            // "with weight", "weighted", "з вагою", "з обтяженням" only say the next numbers are weights.
            s = s.replace(Regex("""(?<!\p{L})(?:with\s+)?(?:extra\s+|additional\s+)?(?:weights?|weighted)(?!\p{L})"""), " with ")
            s = s.replace(Regex("""(?<!\p{L})(?:(?:з|із|зі)\s+)?(?:додатковою\s+|додатковим\s+)?(?:вагою|обтяженням)(?!\p{L})"""), " з ")
            // "3 sets by 10": "by" after a set count is just a joining word; "3 by 10" means 3x10.
            s = s.replace(Regex("""(\d+s)\s+by(?!\p{L})"""), "$1 ")
            s = s.replace(Regex("""(\d(?:kg|r)?)\s*by\s*(?=\d)"""), "$1x")
            s = s.replace(Regex("""(\d(?:kg|r|s)?)\s*[xх×*]\s*(?=\d)"""), "$1x")
            return s
        }
    }
}
