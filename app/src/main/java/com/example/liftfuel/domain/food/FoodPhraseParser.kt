package com.example.liftfuel.domain.food

import com.example.liftfuel.data.local.entity.Food
import com.example.liftfuel.data.local.entity.MealType

/** How much was said: "200 г" → 200 GRAM, "2 яйця" → 2 PIECE, "склянка" → 250 MILLILITRE. */
data class FoodAmount(val value: Double, val unit: FoodUnit)

enum class FoodUnit { GRAM, MILLILITRE, PIECE, SERVING }

/** One food from the phrase. [food] is null when nothing in the catalog matched [words]. */
data class ParsedFood(
    val words: String,
    val food: Food?,
    val amount: FoodAmount?,
    /** Portion in grams (millilitres count as grams); null only when neither food nor grams are known. */
    val grams: Double?,
)

data class FoodParseResult(
    val items: List<ParsedFood>,
    /** "на сніданок", "for lunch" … when the phrase names the meal. */
    val mealType: MealType?,
)

/**
 * Finds which catalog food a few words mean ("курячої грудки", "гречка", "greek yogurt").
 * Every food has aliases made of word stems; the alias with the most matched letters wins.
 */
class FoodMatcher(foods: List<Food>) {

    private class Alias(val food: Food, val stems: List<String>, val rank: Int) {
        val score: Int = stems.sumOf { it.length }
    }

    data class Match(val food: Food, val score: Int)

    private val aliases: List<Alias> = foods.flatMapIndexed { index, food ->
        val rank = FoodNames.rank(food.name).let { if (it == Int.MAX_VALUE) 100_000 + index else it }
        aliasesOf(food).filter { it.isNotEmpty() }.distinct().map { Alias(food, it, rank) }
    }

    fun match(words: List<String>): Match? {
        val tokens = words.flatMap(FoodText::words)
        if (tokens.isEmpty()) return null
        val best = aliases
            .filter { alias -> alias.stems.all { stem -> tokens.any { it.startsWith(stem) } } }
            .maxWithOrNull(compareBy<Alias> { it.score }.thenByDescending { it.rank })
            ?: return null
        return Match(best.food, best.score)
    }

    private fun aliasesOf(food: Food): List<List<String>> = buildList {
        add(mainStems(food.name))
        add(fullStems(food.name))
        FoodNames.builtIn[food.name]?.let { names ->
            add(mainStems(names.uk))
            add(fullStems(names.uk))
            names.aliases.forEach { add(FoodText.words(it)) }
        }
    }

    companion object {
        /** Words that describe preparation, not the food: "Chicken breast, cooked" is found by "chicken breast". */
        private val DESCRIPTORS = setOf(
            "cooked", "raw", "boiled", "baked", "grilled", "roasted", "sliced", "drained", "plain", "whole",
            "skinless", "fat", "free", "light", "frozen", "dried", "unsweetened", "firm", "fresh", "made",
            "the", "and", "a", "with", "in",
        )

        /** Stems of the part of a name before a comma, "(", " with " or " in ": the words people actually say. */
        fun mainStems(name: String): List<String> =
            stems(name.substringBefore(',').substringBefore('(').split(" with ", " in ", " з ", " із ", " в ", " на ").first())

        /** All words of a name, so a combination ("курка карі з рисом", "chicken curry with rice") beats its parts. */
        fun fullStems(name: String): List<String> = stems(name.substringBefore('('))

        private fun stems(text: String): List<String> =
            FoodText.words(text)
                .filter { it.length >= 3 && it.none(Char::isDigit) && it !in DESCRIPTORS }
                .map { if (FoodText.isCyrillic(it)) FoodText.ukStem(it) else FoodText.enStem(it) }
    }
}

/**
 * Turns a typed or dictated meal into foods and portions, offline:
 * "200 г курячої грудки, 150 г рису і банан на обід" →
 *   chicken breast 200 g · white rice 150 g · banana 1 serving · meal = lunch.
 *
 * Foods are separated by commas, "і / та / and", or simply by a new amount ("200 г курки 150 г рису").
 * "з / with" splits two foods unless the catalog has the combination ("кава з молоком" → latte).
 * Without an amount, one serving of the food is used (100 g if it has no serving size).
 */
class FoodPhraseParser(private val matcher: FoodMatcher) {

    private sealed interface Tok {
        data class Number(val value: Double) : Tok
        data class Unit(val unit: FoodUnit, val factor: Double) : Tok
        data class Word(val text: String) : Tok
        data object With : Tok
    }

    private class Draft {
        var amount: FoodAmount? = null
        var amountFirst = false
        var pendingNumber: Double? = null
        val words = mutableListOf<String>()
        val hasAmount get() = amount != null || pendingNumber != null
    }

    fun parse(text: String): FoodParseResult {
        var mealType: MealType? = null
        val items = mutableListOf<ParsedFood>()
        for (chunk in chunks(normalize(text))) {
            val tokens = tokenize(chunk).filter { tok ->
                if (tok is Tok.Word) {
                    MEAL_WORDS.entries.firstOrNull { (stem, _) -> tok.text.startsWith(stem) }?.let { mealType = it.value; return@filter false }
                    tok.text !in FILLERS
                } else {
                    true
                }
            }
            items += mergeRepeats(splitWith(tokens).flatMap(::itemsOf))
        }
        return FoodParseResult(items, mealType)
    }

    /** "рис з куркою" → two foods, but "кава з молоком" stays one (latte) when the whole matches better. */
    private fun splitWith(tokens: List<Tok>): List<List<Tok>> {
        val at = tokens.indexOfFirst { it == Tok.With }
        if (at < 0) return listOf(tokens)
        val left = tokens.subList(0, at)
        val right = tokens.subList(at + 1, tokens.size)
        val whole = score(tokens)
        return if (whole > 0 && whole > maxOf(score(left), score(right))) {
            listOf(tokens.filter { it != Tok.With })
        } else {
            listOf(left) + splitWith(right)
        }
    }

    private fun score(tokens: List<Tok>): Int =
        matcher.match(tokens.filterIsInstance<Tok.Word>().map { it.text })?.score ?: 0

    /** "яєчня з двох яєць": the same food twice in a row is one food with the amount that was said. */
    private fun mergeRepeats(items: List<ParsedFood>): List<ParsedFood> = items.fold(mutableListOf()) { acc, item ->
        val previous = acc.lastOrNull()
        if (previous != null && item.food != null && previous.food == item.food && (previous.amount == null || item.amount == null)) {
            acc[acc.lastIndex] = (if (previous.amount != null) previous else item).copy(words = previous.words + " " + item.words)
        } else {
            acc += item
        }
        acc
    }

    /** Several foods can follow each other without "і": a new amount after a complete food starts the next one. */
    private fun itemsOf(tokens: List<Tok>): List<ParsedFood> {
        val drafts = mutableListOf(Draft())
        for (tok in tokens) {
            var draft = drafts.last()
            when (tok) {
                is Tok.Number -> {
                    if (draft.hasAmount && draft.words.isNotEmpty() || draft.amount != null) {
                        draft = Draft().also { drafts += it }
                    }
                    draft.pendingNumber = tok.value
                    if (draft.words.isEmpty()) draft.amountFirst = true
                }
                is Tok.Unit -> {
                    if (draft.amount != null && draft.words.isNotEmpty()) draft = Draft().also { drafts += it }
                    val count = draft.pendingNumber ?: 1.0
                    draft.amount = FoodAmount(count * tok.factor, tok.unit)
                    draft.pendingNumber = null
                    if (draft.words.isEmpty()) draft.amountFirst = true
                }
                is Tok.Word -> {
                    // "курка 200 г рис": words after an amount that followed other words are the next food.
                    if (draft.hasAmount && draft.words.isNotEmpty() && !draft.amountFirst) draft = Draft().also { drafts += it }
                    draft.words += tok.text
                }
                Tok.With -> Unit
            }
        }
        return drafts.filter { it.words.isNotEmpty() || it.hasAmount }.mapNotNull(::finish)
    }

    private fun finish(draft: Draft): ParsedFood? {
        if (draft.words.isEmpty()) return null
        val amount = draft.amount ?: draft.pendingNumber?.let { n ->
            // A bare number: "банан 120" is grams, "2 яйця" is pieces.
            if (n > BARE_NUMBER_MAX_PIECES) FoodAmount(n, FoodUnit.GRAM) else FoodAmount(n, FoodUnit.PIECE)
        }
        val food = matcher.match(draft.words)?.food
        return ParsedFood(
            words = draft.words.joinToString(" "),
            food = food,
            amount = amount,
            grams = gramsFor(amount, food),
        )
    }

    private fun chunks(text: String): List<String> =
        text.split(Regex("""[,;+\n]|\s(?:і|й|та|а|and|plus|плюс|also|також)\s""")).map { it.trim() }.filter { it.isNotEmpty() }

    private fun tokenize(chunk: String): List<Tok> {
        val raw = Regex("""\d+(?:\.\d+)?|\p{L}+""").findAll(chunk).map { it.value }.toList()
        val out = mutableListOf<Tok>()
        var i = 0
        while (i < raw.size) {
            val word = raw[i]
            val next = raw.getOrNull(i + 1)
            when {
                word.first().isDigit() -> out += Tok.Number(word.toDouble())
                // "чайна ложка" / "столова ложка"
                word.startsWith("чайн") && next != null && next.startsWith("ложк") -> { out += Tok.Unit(FoodUnit.GRAM, 5.0); i++ }
                word.startsWith("столов") && next != null && next.startsWith("ложк") -> { out += Tok.Unit(FoodUnit.GRAM, 15.0); i++ }
                word in WITH_WORDS -> out += Tok.With
                COUNT_WORDS[word] != null -> out += Tok.Number(COUNT_WORDS.getValue(word))
                else -> unitOf(word)?.let { out += it } ?: run { out += Tok.Word(word) }
            }
            i++
        }
        return out
    }

    companion object {
        private const val BARE_NUMBER_MAX_PIECES = 20.0
        private const val DEFAULT_GRAMS = 100.0

        /** Grams for an amount of a food: pieces and servings use the food's serving size. */
        fun gramsFor(amount: FoodAmount?, food: Food?): Double? {
            val serving = food?.servingSizeG ?: DEFAULT_GRAMS
            return when (amount?.unit) {
                FoodUnit.GRAM, FoodUnit.MILLILITRE -> amount.value
                FoodUnit.PIECE, FoodUnit.SERVING -> if (food == null) null else amount.value * serving
                null -> if (food == null) null else serving
            }?.let { Math.round(it * 10) / 10.0 }
        }

        /** Lower-case, no apostrophes, "1,5" → "1.5", percentages removed ("йогурт 2%" is a name, not an amount). */
        fun normalize(text: String): String {
            var s = text.lowercase().replace(Regex("[ʼ'’`]"), "")
            s = s.replace("½", " 0.5 ")
            s = s.replace(Regex("""(\d+),(\d+)"""), "$1.$2")
            s = s.replace(Regex("""\d+(?:\.\d+)?\s*%"""), " ")
            // A full stop ends a food (speech recognition adds them), unless it's a decimal point.
            s = s.replace(Regex("""(?<!\d)\.|\.(?!\d)"""), ";")
            return " $s "
        }

        private fun unitOf(word: String): Tok.Unit? = when {
            word in setOf("г", "гр", "g", "gr", "gram", "grams", "gramm", "грамм") || word.startsWith("грам") -> Tok.Unit(FoodUnit.GRAM, 1.0)
            word in setOf("кг", "kg", "кіло", "kilo") || word.startsWith("кілограм") || word.startsWith("kilogram") -> Tok.Unit(FoodUnit.GRAM, 1000.0)
            word in setOf("мл", "ml") || word.startsWith("мілілітр") || word.startsWith("millilit") -> Tok.Unit(FoodUnit.MILLILITRE, 1.0)
            word in setOf("л", "l") || word.startsWith("літр") || word.startsWith("liter") || word.startsWith("litre") -> Tok.Unit(FoodUnit.MILLILITRE, 1000.0)
            word.startsWith("склян") || word.startsWith("чашк") || word.startsWith("кружк") ||
                word in setOf("cup", "cups", "glass", "glasses", "mug") -> Tok.Unit(FoodUnit.MILLILITRE, 250.0)
            word.startsWith("ложк") || word.startsWith("ложок") || word.startsWith("tablespoon") ||
                word in setOf("tbsp", "spoon", "spoons") -> Tok.Unit(FoodUnit.GRAM, 15.0)
            word.startsWith("teaspoon") || word == "tsp" -> Tok.Unit(FoodUnit.GRAM, 5.0)
            word in setOf("шт", "pcs", "pc") || word.startsWith("штук") || word.startsWith("шматок") || word.startsWith("шматк") ||
                word.startsWith("скибк") || word.startsWith("скибок") || word.startsWith("кусо") || word.startsWith("кусоч") ||
                word.startsWith("piece") || word.startsWith("slice") -> Tok.Unit(FoodUnit.PIECE, 1.0)
            word.startsWith("порці") || word.startsWith("тарілк") || word.startsWith("serving") ||
                word.startsWith("portion") || word.startsWith("bowl") || word.startsWith("plate") -> Tok.Unit(FoodUnit.SERVING, 1.0)
            else -> null
        }

        private val COUNT_WORDS: Map<String, Double> = mapOf(
            "один" to 1.0, "одна" to 1.0, "одне" to 1.0, "одну" to 1.0, "одного" to 1.0, "одним" to 1.0,
            "два" to 2.0, "дві" to 2.0, "двох" to 2.0, "три" to 3.0, "трьох" to 3.0, "чотири" to 4.0,
            "пять" to 5.0, "шість" to 6.0, "сім" to 7.0, "вісім" to 8.0, "девять" to 9.0, "десять" to 10.0,
            "пів" to 0.5, "половина" to 0.5, "половину" to 0.5, "половинка" to 0.5, "половинку" to 0.5,
            "півтора" to 1.5, "півтори" to 1.5,
            "a" to 1.0, "an" to 1.0, "one" to 1.0, "two" to 2.0, "three" to 3.0, "four" to 4.0, "five" to 5.0,
            "six" to 6.0, "seven" to 7.0, "eight" to 8.0, "nine" to 9.0, "ten" to 10.0, "half" to 0.5, "couple" to 2.0,
        )

        private val WITH_WORDS = setOf("з", "із", "зі", "with")

        /** Stems of meal names: "на сніданок", "на обід", "for dinner". */
        private val MEAL_WORDS: Map<String, MealType> = linkedMapOf(
            "сніданк" to MealType.BREAKFAST, "сніданок" to MealType.BREAKFAST, "breakfast" to MealType.BREAKFAST,
            "обід" to MealType.LUNCH, "lunch" to MealType.LUNCH,
            "вечер" to MealType.DINNER, "dinner" to MealType.DINNER, "supper" to MealType.DINNER,
            "перекус" to MealType.SNACK, "snack" to MealType.SNACK,
        )

        private val FILLERS = setOf(
            "я", "i", "на", "for", "у", "в", "до", "для", "the", "of", "some", "трохи", "сьогодні", "today",
            "зїв", "зїла", "зїли", "їв", "їла", "їли", "випив", "випила", "випили", "ate", "had", "eat", "drank", "drink",
            "приблизно", "about", "around", "десь", "близько", "ще", "ну", "ok", "окей", "було", "мав", "мала",
        )
    }
}
