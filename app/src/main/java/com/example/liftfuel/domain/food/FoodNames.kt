package com.example.liftfuel.domain.food

/**
 * Ukrainian names and extra search words for the built-in foods, which are stored with English names
 * (like ExerciseNames for exercises). Used to show foods in Ukrainian, to search "курка" or "гречка",
 * and to understand dictated meals.
 *
 * Aliases are word stems: an alias matches when every stem starts one of the typed words, so
 * "курк" matches "курка", "курку" and "куркою". The order of this map breaks ties (the first food wins),
 * so the everyday choice comes first ("Chicken breast, cooked" before "Chicken breast, raw").
 */
object FoodNames {

    class Names(val uk: String, val aliases: List<String> = emptyList())

    private fun n(uk: String, vararg aliases: String) = Names(uk, aliases.toList())

    val builtIn: Map<String, Names> = linkedMapOf(
        // ---- Meat & fish ----
        "Chicken breast, cooked" to n("Куряча грудка, готова", "курк", "куряч", "курят", "курин", "філе курк", "chicken"),
        "Chicken breast, raw" to n("Куряча грудка, сира", "сир курк", "сир куряч", "сир куряч грудк", "raw chicken", "raw chicken breast"),
        "Chicken thigh, cooked, skinless" to n("Куряче стегно", "стегн", "chicken thigh"),
        "Turkey breast, cooked" to n("Філе індички", "індич", "індик", "turkey"),
        "Beef mince 5% fat, cooked" to n("Яловичий фарш 5%", "фарш", "яловичин", "mince", "ground beef"),
        "Beef mince 20% fat, cooked" to n("Яловичий фарш 20%", "жирн фарш", "котлет", "fatty mince", "meatball"),
        "Sirloin steak, cooked" to n("Стейк з яловичини", "стейк", "steak"),
        "Pork loin, cooked" to n("Свиняча корейка", "свинин", "свинят", "свиняч", "корейк", "pork"),
        "Back bacon, grilled" to n("Бекон", "бекон", "bacon"),
        "Ham, sliced" to n("Шинка", "шинк", "ham"),
        "Pork sausage, grilled" to n("Свиняча ковбаска", "ковбас", "сосиск", "sausage"),
        "Salmon fillet, baked" to n("Лосось, запечений", "лосос", "сьомг", "salmon"),
        "Smoked salmon" to n("Копчений лосось", "копчен лосос", "копчен сьомг"),
        "Tuna, canned in water, drained" to n("Тунець консервований", "тунц", "тунец", "tuna"),
        "Cod fillet, baked" to n("Тріска, запечена", "тріск", "cod"),
        "Prawns, cooked" to n("Креветки", "кревет", "prawn", "shrimp"),
        "Mackerel, cooked" to n("Скумбрія", "скумбр", "mackerel"),
        "Sardines in olive oil, drained" to n("Сардини в олії", "сардин", "sardine"),

        // ---- Dairy & eggs ----
        "Egg, whole, boiled" to n("Яйце варене", "яйц", "яєць", "яєчн", "egg"),
        "Egg white" to n("Яєчний білок", "яєчн білк", "яєчн білок", "білк яєць", "egg white"),
        "Omelette with cheese" to n("Омлет із сиром", "омлет", "омлет сир", "omelet"),
        "Milk, semi-skimmed" to n("Молоко 1,5–2,5%", "молок", "milk"),
        "Milk, whole" to n("Молоко 3,2%", "цільн молок", "жирн молок", "whole milk"),
        "Milk, skimmed" to n("Молоко знежирене", "знежир молок", "skim milk", "skimmed milk"),
        "Greek yogurt 0% fat" to n("Грецький йогурт 0%", "йогурт", "грецьк йогурт", "yoghurt", "yogurt"),
        "Greek yogurt, full fat" to n("Грецький йогурт 10%", "жирн йогурт", "жирн грецьк"),
        "Natural yogurt, low fat" to n("Натуральний йогурт", "натурал йогурт", "natural yog"),
        "Skyr, plain" to n("Скір", "скір", "скир", "skyr"),
        "Cottage cheese" to n("Сир кисломолочний", "сир", "кисломол", "творог", "творож", "cottage"),
        "Quark, fat-free" to n("Сир знежирений", "знежир сир", "quark"),
        "High-protein pudding" to n("Протеїновий пудинг", "пудинг", "pudding"),
        "Cheddar cheese" to n("Сир чеддер", "чеддер", "тверд сир", "cheddar", "cheese"),
        "Mozzarella" to n("Моцарела", "моцар", "mozzar"),
        "Feta cheese" to n("Фета", "фет", "бринз", "feta"),
        "Parmesan" to n("Пармезан", "пармез", "parmes"),
        "Halloumi" to n("Халумі", "халум", "hallou"),
        "Cream cheese, light" to n("Вершковий сир, легкий", "вершков сир", "крем сир", "філадельф", "cream cheese"),
        "Kefir 2.5%" to n("Кефір 2,5%", "кефір", "kefir"),
        "Sour cream 15%" to n("Сметана 15%", "сметан", "sour cream"),
        "Syrnyky (cottage cheese pancakes)" to n("Сирники", "сирник", "syrnyk"),

        // ---- Grains, bread & potatoes ----
        "White rice, cooked" to n("Рис білий, варений", "рис", "rice"),
        "Brown rice, cooked" to n("Рис бурий", "бур рис", "brown rice"),
        "Basmati rice, cooked" to n("Рис басматі", "басмат", "basmati"),
        "Buckwheat, cooked" to n("Гречка, варена", "гречк", "гречан", "buckwheat"),
        "Pasta, cooked" to n("Макарони, варені", "макарон", "паст", "спагет", "pasta", "spaghetti"),
        "Wholewheat pasta, cooked" to n("Макарони цільнозернові", "цільнозерн макарон", "wholewheat pasta"),
        "Egg noodles, cooked" to n("Яєчна локшина", "локшин", "noodle"),
        "Couscous, cooked" to n("Кускус", "кускус", "couscous"),
        "Quinoa, cooked" to n("Кіноа", "кіноа", "quinoa"),
        "Oats, rolled" to n("Вівсяні пластівці", "вівсян", "геркулес", "oat"),
        "Porridge made with water" to n("Вівсянка на воді", "вівсян вод", "каш", "porridge"),
        "Granola" to n("Гранола", "гранол", "granola"),
        "Corn flakes" to n("Кукурудзяні пластівці", "кукурудз пласт", "корнфлекс", "cornflake"),
        "Wheat biscuit cereal" to n("Пшеничні пластівці (Weetabix)", "пшенич пласт", "weetabix"),
        "White bread" to n("Білий хліб", "хліб", "батон", "тост", "bread", "toast"),
        "Wholemeal bread" to n("Цільнозерновий хліб", "цільнозерн хліб", "чорн хліб", "житн хліб", "wholemeal"),
        "Sourdough bread" to n("Хліб на заквасці", "заквас", "sourdough"),
        "Bagel, plain" to n("Бейгл", "бейгл", "бублик", "bagel"),
        "Flour tortilla wrap" to n("Тортилья пшенична", "тортиль", "лаваш", "tortilla", "wrap"),
        "Pitta bread" to n("Піта", "піт", "pitta", "pita"),
        "Rice cakes" to n("Рисові хлібці", "хлібц", "rice cake"),
        "Potatoes, boiled" to n("Картопля варена", "картоп", "бульб", "пюре", "potato"),
        "Sweet potato, baked" to n("Батат", "батат", "sweet potato"),

        // ---- Fruit ----
        "Banana" to n("Банан", "банан"),
        "Apple" to n("Яблуко", "яблук"),
        "Orange" to n("Апельсин", "апельсин"),
        "Pear" to n("Груша", "груш"),
        "Kiwi" to n("Ківі", "ківі"),
        "Strawberries" to n("Полуниця", "полуниц", "клубник"),
        "Blueberries" to n("Лохина", "лохин", "чорниц"),
        "Raspberries" to n("Малина", "малин"),
        "Grapes" to n("Виноград", "виноград"),
        "Pineapple" to n("Ананас", "ананас"),
        "Mango" to n("Манго", "манго"),
        "Watermelon" to n("Кавун", "кавун"),
        "Avocado" to n("Авокадо", "авокад"),
        "Dates, dried" to n("Фініки", "фінік"),
        "Raisins" to n("Родзинки", "родзин", "ізюм"),

        // ---- Vegetables ----
        "Broccoli, boiled" to n("Броколі", "брокол"),
        "Spinach, raw" to n("Шпинат", "шпинат"),
        "Carrots" to n("Морква", "морк"),
        "Tomatoes" to n("Помідори", "помідор", "томат"),
        "Cucumber" to n("Огірок", "огір"),
        "Red pepper" to n("Червоний перець", "перец", "перц", "pepper"),
        "Onion" to n("Цибуля", "цибул"),
        "Mixed salad leaves" to n("Листя салату", "салат", "salad"),
        "Green beans, boiled" to n("Стручкова квасоля", "стручк", "green bean"),
        "Mushrooms" to n("Печериці", "гриб", "печериц"),
        "Courgette" to n("Кабачок", "кабач", "цукіні", "zucchini"),
        "Cauliflower" to n("Цвітна капуста", "цвітн капуст", "капуст"),
        "Asparagus" to n("Спаржа", "спарж", "аспараг"),
        "Sweetcorn" to n("Кукурудза", "кукурудз", "corn"),
        "Peas, boiled" to n("Зелений горошок", "горош", "pea"),
        "Mixed vegetables, frozen, cooked" to n("Овочева суміш", "овоч", "mixed veg"),

        // ---- Legumes, nuts & seeds ----
        "Chickpeas, cooked" to n("Нут", "нут", "chickpea"),
        "Lentils, cooked" to n("Сочевиця", "сочевиц", "lentil"),
        "Black beans, cooked" to n("Чорна квасоля", "чорн квасол", "black bean"),
        "Red kidney beans, cooked" to n("Червона квасоля", "квасол", "kidney bean"),
        "Baked beans in tomato sauce" to n("Квасоля в томатному соусі", "квасол томат", "baked bean"),
        "Edamame" to n("Едамаме", "едамам"),
        "Tofu, firm" to n("Тофу", "тофу"),
        "Hummus" to n("Хумус", "хумус"),
        "Peanut butter" to n("Арахісова паста", "арахісов паст", "арахісов масл", "peanut butter"),
        "Peanuts, roasted" to n("Арахіс", "арахіс"),
        "Almonds" to n("Мигдаль", "мигдал"),
        "Walnuts" to n("Волоські горіхи", "горіх", "волоськ"),
        "Cashews" to n("Кешʼю", "кешю"),
        "Chia seeds" to n("Насіння чіа", "чіа"),

        // ---- Fats & oils ----
        "Olive oil" to n("Оливкова олія", "олив", "олі"),
        "Sunflower oil" to n("Соняшникова олія", "соняшн", "sunflower"),
        "Butter" to n("Вершкове масло", "масл", "вершков масл"),
        "Mayonnaise" to n("Майонез", "майонез", "mayo"),

        // ---- Snacks & sweets ----
        "Protein bar" to n("Протеїновий батончик", "батонч", "протеї батонч"),
        "Granola bar" to n("Злаковий батончик", "злаков батонч", "мюсл батонч"),
        "Dark chocolate 70%" to n("Чорний шоколад 70%", "чорн шоколад", "гірк шоколад"),
        "Milk chocolate" to n("Молочний шоколад", "шоколад", "chocolate"),
        "Potato crisps" to n("Чипси", "чипс", "crisp", "chips"),
        "Popcorn, air-popped" to n("Попкорн", "попкорн"),
        "Digestive biscuit" to n("Печиво", "печив", "biscuit", "cookie"),
        "Croissant" to n("Круасан", "круасан"),
        "Blueberry muffin" to n("Мафін", "мафін", "кекс", "muffin"),
        "Vanilla ice cream" to n("Морозиво", "морозив", "пломбір", "ice cream"),
        "Gummy sweets" to n("Желейні цукерки", "цукерк", "желейк", "мармелад", "gummy", "sweets"),
        "Honey" to n("Мед", "мед"),
        "Strawberry jam" to n("Полуничний джем", "джем", "варення", "jam"),
        "White sugar" to n("Цукор", "цукор", "цукр", "sugar"),

        // ---- Drinks ----
        "Orange juice" to n("Апельсиновий сік", "сік", "сок", "juice"),
        "Fruit smoothie" to n("Фруктовий смузі", "смузі", "smoothie"),
        "Cola" to n("Кола", "кола", "коли", "колу", "coca"),
        "Cola, zero sugar" to n("Кола без цукру", "кол зеро", "coke zero", "cola zero", "diet coke"),
        "Coffee, black" to n("Кава чорна", "кав", "американо", "еспресо", "coffee", "espresso"),
        "Latte, semi-skimmed milk" to n("Лате", "лате", "капучин", "кав молок", "cappuccino", "coffee milk"),
        "Oat drink" to n("Вівсяне молоко", "вівсян молок", "oat milk"),
        "Soya drink, unsweetened" to n("Соєве молоко", "соєв", "soy milk", "soya milk"),
        "Isotonic sports drink" to n("Ізотонік", "ізотон", "isotonic"),

        // ---- Supplements ----
        "Whey protein powder" to n("Сироватковий протеїн", "протеї", "сироватк", "whey", "protein"),
        "Casein protein powder" to n("Казеїн", "казеїн", "casein"),

        // ---- Ready meals ----
        "Chicken curry with rice" to n("Курка карі з рисом", "карі", "карі рис", "curry rice"),
        "Spaghetti bolognese" to n("Спагеті болоньєзе", "болонь"),
        "Shepherd's pie" to n("Запіканка з фаршем і пюре", "запіканк", "shepherd"),
        "Chicken stir-fry with vegetables" to n("Курка з овочами (вок)", "вок", "курк овоч", "stir fry"),
        "Chicken burrito" to n("Буріто з куркою", "буріт", "буррит", "буріт курк"),
        "Chicken salad wrap" to n("Рол з куркою", "шаурм", "шаверм", "рол курк", "chicken wrap"),
        "Tuna mayo sandwich" to n("Сендвіч з тунцем", "сендвіч", "бутерброд", "сендвіч тун", "sandwich"),
        "Chicken Caesar salad" to n("Салат Цезар", "цезар", "caesar"),
        "Overnight oats with milk" to n("Лінива вівсянка", "лінив вівсян", "вівсян молок"),
        "Chicken noodle soup" to n("Курячий суп з локшиною", "суп", "бульйон", "суп локшин", "soup"),
        "Margherita pizza" to n("Піца Маргарита", "піц", "pizza"),
        "Beef burger in a bun" to n("Бургер", "бургер", "гамбургер", "burger"),
        "French fries" to n("Картопля фрі", "фрі", "картоп фрі", "fries"),
        "Chicken nuggets" to n("Курячі нагетси", "нагетс", "наггетс", "nugget"),
        "Salmon nigiri" to n("Суші з лососем", "суш", "нігір", "sushi"),
        "Borscht" to n("Борщ", "борщ", "borsch"),
        "Varenyky with potato" to n("Вареники з картоплею", "вареник", "вареник картоп", "varenyk", "dumpling"),

        // ---- Sauces ----
        "Tomato ketchup" to n("Кетчуп", "кетчуп"),
        "Soy sauce" to n("Соєвий соус", "соєв соус"),
        "Basil pesto" to n("Песто", "песто"),
        "Tomato pasta sauce" to n("Томатний соус", "томат соус", "соус", "pasta sauce"),
        "Sweet chilli sauce" to n("Солодкий соус чилі", "чилі", "chilli"),
    )

    private val order: Map<String, Int> = builtIn.keys.withIndex().associate { it.value to it.index }

    fun ukrainian(name: String): String? = builtIn[name]?.uk

    /** Position in [builtIn]; foods that aren't built in come after all built-in ones. */
    fun rank(name: String): Int = order[name] ?: Int.MAX_VALUE

    /**
     * English names of built-in foods that match a typed search by their Ukrainian name or aliases
     * ("кур" → chicken, "гречка" → buckwheat, "shrimp" → prawns), best matches first.
     */
    fun search(query: String, limit: Int = 20): List<String> {
        val tokens = FoodText.words(query).filter { it.length >= 2 }
        if (tokens.isEmpty()) return emptyList()
        return builtIn.entries
            .filter { (_, names) ->
                val ukWords = FoodText.words(names.uk)
                val stems = names.aliases.flatMap { FoodText.words(it) } + ukWords.filter { it.length >= 3 }.map(FoodText::ukStem)
                tokens.all { token ->
                    ukWords.any { it.startsWith(token) } || stems.any { it.length >= 3 && (token.startsWith(it) || it.startsWith(token)) }
                }
            }
            // Foods whose Ukrainian name starts with what was typed come first.
            .sortedBy { (_, names) -> if (names.uk.lowercase().startsWith(tokens.first())) 0 else 1 }
            .take(limit)
            .map { it.key }
    }
}

/** Word helpers shared by food search and the dictated-meal parser. */
object FoodText {
    /** Lower-case words without apostrophes; anything that isn't a letter or digit separates words. */
    fun words(text: String): List<String> =
        text.lowercase()
            .replace(Regex("[ʼ'’`]"), "")
            .split(Regex("[^\\p{L}\\d]+"))
            .filter { it.isNotEmpty() }

    /**
     * "курка" → "курк", "яйце" → "яйц", "кавун" → "кавун", "рис" → "рис": drops a final vowel (or ь) and keeps
     * at most 5 letters, so other forms of the word ("курку", "яйця", "кавуна") still start with the stem.
     */
    fun ukStem(word: String): String {
        val base = if (word.length > 3 && word.last() in UK_ENDINGS) word.dropLast(1) else word
        return base.take(5)
    }

    private const val UK_ENDINGS = "аяоеєиіїуюйь"

    /** "potatoes" → "potato", "prawns" → "prawn", "strawberries" → "strawb". */
    fun enStem(word: String): String = (if (word.length > 3) word.removeSuffix("s") else word).take(6)

    fun isCyrillic(word: String): Boolean = word.any { it in 'а'..'я' || it in "іїєґ" }
}
