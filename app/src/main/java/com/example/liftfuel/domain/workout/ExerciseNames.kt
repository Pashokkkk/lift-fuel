package com.example.liftfuel.domain.workout

/**
 * Ukrainian names and spoken/typed synonyms for the built-in exercises (keyed by the English
 * catalog name). Each alias is a list of word stems separated by spaces: "жим леж" matches
 * "жим лежачи", "жим штанги лежа" and so on — every stem must start one of the typed words.
 */
object ExerciseNames {

    data class Names(val uk: String, val aliases: List<String>)

    private fun n(uk: String, vararg aliases: String) = Names(uk, aliases.toList())

    val builtIn: Map<String, Names> = mapOf(
        // Chest
        "Barbell bench press" to n("Жим штанги лежачи", "жим леж", "жим штанг леж", "bench", "bench press", "жим лаві"),
        "Incline barbell bench press" to n(
            "Жим штанги на похилій лаві", "жим похил", "жим кут", "incline bench", "incline barbell", "incline",
        ),
        "Dumbbell bench press" to n("Жим гантелей лежачи", "жим гантел", "жим гантел леж", "dumbbell bench", "db bench"),
        "Incline dumbbell press" to n(
            "Жим гантелей на похилій лаві", "жим гантел похил", "жим гантел кут", "incline dumbbell", "incline db",
        ),
        "Chest press machine" to n("Жим у тренажері на груди", "жим груд", "тренажер груд", "chest press"),
        "Cable fly" to n("Зведення рук у кросовері", "кросовер", "зведен", "cable fly", "fly", "crossover"),
        "Push-up" to n("Віджимання", "віджиман", "push up", "pushup"),
        "Dips" to n("Віджимання на брусах", "брус", "dip"),
        // Back
        "Deadlift" to n("Станова тяга", "станов", "deadlift"),
        "Barbell row" to n("Тяга штанги в нахилі", "тяга штанг", "тяга нахил", "тяга штанг нахил", "barbell row", "bent row", "row"),
        "Lat pulldown" to n("Тяга верхнього блока", "тяга верхн", "верхн блок", "тяга груд", "pulldown", "lat"),
        "Seated cable row" to n("Тяга нижнього блока", "тяга нижн", "нижн блок", "горизонт тяг", "seated row", "cable row"),
        "One-arm dumbbell row" to n(
            "Тяга гантелі однією рукою", "тяга гантел", "тяга гантел нахил", "dumbbell row", "db row", "one arm row",
        ),
        "Pull-up" to n("Підтягування", "підтяг", "pull up", "pullup"),
        "Chin-up" to n("Підтягування зворотним хватом", "підтяг зворот", "chin"),
        // Shoulders
        "Overhead press" to n(
            "Жим штанги стоячи", "жим стоя", "жим штанг стоя", "армійськ", "жим над голов", "overhead", "ohp", "military",
        ),
        "Seated dumbbell shoulder press" to n(
            "Жим гантелей сидячи", "жим гантел сид", "жим сид", "shoulder press", "dumbbell shoulder", "seated press",
        ),
        "Lateral raise" to n("Махи гантелями в сторони", "мах", "мах сторон", "розвод сторон", "lateral", "side raise"),
        "Face pull" to n("Тяга канату до обличчя", "тяга облич", "face pull", "facepull"),
        "Rear delt fly machine" to n(
            "Розведення на задню дельту", "задн дельт", "мах нахил", "rear delt", "reverse fly",
        ),
        // Biceps
        "Barbell curl" to n("Підйом штанги на біцепс", "біцепс", "біцепс штанг", "згинан штанг", "barbell curl", "curl"),
        "Dumbbell curl" to n("Підйом гантелей на біцепс", "біцепс гантел", "згинан гантел", "dumbbell curl", "db curl"),
        "Hammer curl" to n("Молотки", "молот", "hammer"),
        "Cable curl" to n("Згинання рук на блоці", "біцепс блок", "згинан рук блок", "cable curl"),
        "Preacher curl machine" to n("Згинання рук у тренажері Скотта", "скот", "preacher"),
        // Triceps
        "Triceps pushdown" to n(
            "Розгинання рук на блоці", "розгин блок", "розгин рук", "трицепс блок", "трицепс", "pushdown", "pressdown",
        ),
        "Overhead cable triceps extension" to n(
            "Розгинання рук з-за голови", "розгин голов", "трицепс голов", "overhead extension", "overhead triceps",
        ),
        "Skull crusher" to n("Французький жим", "французьк", "skull", "french press"),
        "Close-grip bench press" to n(
            "Жим лежачи вузьким хватом", "вузьк", "жим вузьк", "жим леж вузьк", "close grip", "close bench",
        ),
        // Legs
        "Back squat" to n("Присідання зі штангою", "присід", "присід штанг", "squat"),
        "Front squat" to n("Фронтальні присідання", "фронтальн", "присід груд", "front squat"),
        "Leg press" to n("Жим ногами", "жим ног", "жим ніг", "жим ног тренажер", "платформ", "leg press"),
        "Hack squat" to n("Гак-присідання", "гак", "хак", "hack"),
        "Leg extension" to n("Розгинання ніг у тренажері", "розгин ніг", "розгин ног", "leg extension"),
        "Bulgarian split squat" to n("Болгарські випади", "болгарськ", "bulgarian", "split squat"),
        "Goblet squat" to n("Гоблет-присідання", "гоблет", "goblet"),
        "Walking lunge" to n("Випади в ходьбі", "випад", "lunge"),
        "Romanian deadlift" to n("Румунська тяга", "румун", "мертв тяг", "romanian deadlift", "romanian", "rdl"),
        "Lying leg curl" to n(
            "Згинання ніг лежачи", "згинан ніг", "згинан ног", "згинан ніг леж", "згинан ног леж", "leg curl", "lying curl",
        ),
        "Seated leg curl" to n("Згинання ніг сидячи", "згинан ніг сид", "згинан ног сид", "seated leg curl", "seated curl"),
        "Hip thrust" to n("Сідничний міст зі штангою", "міст", "хіп", "траст", "hip thrust", "thrust"),
        "Cable kickback" to n("Відведення ноги на блоці", "відведен ног", "відведен ніг", "kickback"),
        "Standing calf raise" to n("Підйом на носки стоячи", "ікр", "литк", "носк", "calf", "calves"),
        "Seated calf raise" to n("Підйом на носки сидячи", "ікр сид", "литк сид", "носк сид", "seated calf"),
        // Core
        "Hanging leg raise" to n("Підйом ніг у висі", "підйом ніг", "підйом ног", "підйом ніг вис", "hanging", "leg raise"),
        "Cable crunch" to n("Скручування на блоці", "скручуван", "crunch"),
        "Ab wheel rollout" to n("Ролик для преса", "ролик", "колес", "ab wheel", "rollout"),
        // Full body
        "Kettlebell swing" to n("Махи гирею", "мах гир", "гир", "swing", "kettlebell"),
        // Cardio
        "Running" to n(
            "Біг", "біг", "пробіж", "побіг", "бігов доріжк", "доріжк", "run", "ran", "jog", "treadmill",
        ),
        "Walking" to n(
            "Ходьба", "ходьб", "ходил", "пройш", "прогулян", "крокув", "ходьб доріжк", "walk", "walk treadmill", "hike",
        ),
        "Stationary bike" to n(
            "Велотренажер", "вело", "велик", "крутил педал", "bike", "cycling", "cycle", "biking", "spin",
        ),
        "Elliptical" to n("Еліпсоїд", "еліпс", "орбітрек", "elliptical", "eliptical", "cross trainer"),
        "Rowing machine" to n("Гребний тренажер", "гребн", "гребл", "веслув", "rowing", "rower", "erg"),
        "Stair climber" to n("Степер", "степер", "сходинк", "сходах", "сходам", "тренаж сход", "stair", "stepper", "stairmaster"),
        "Jump rope" to n("Скакалка", "скакалк", "jump rope", "skipping", "rope jump"),
        "Swimming" to n("Плавання", "плаван", "плава", "басейн", "swim"),
    )

    /** Ukrainian name of a built-in exercise, or null for custom ones. */
    fun ukrainian(englishName: String): String? = builtIn[englishName]?.uk
}
