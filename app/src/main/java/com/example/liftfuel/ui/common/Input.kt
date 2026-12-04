package com.example.liftfuel.ui.common

/** Allowed ranges for body data typed by the user (onboarding and weigh-ins). */
object BodyLimits {
    val AGE_YEARS = 18..90
    val HEIGHT_CM = 120.0..230.0
    val WEIGHT_KG = 30.0..300.0
}

/** "72,5" and "72.5" both work, whatever the keyboard's locale. */
fun parseDecimal(text: String): Double? = text.trim().replace(',', '.').toDoubleOrNull()

/** Keeps only digits and one decimal separator, e.g. while typing a weight. */
fun sanitizeDecimal(text: String, maxLength: Int = 5): String {
    val builder = StringBuilder()
    var hasSeparator = false
    for (char in text) {
        when {
            char.isDigit() -> builder.append(char)
            (char == '.' || char == ',') && !hasSeparator -> {
                hasSeparator = true
                builder.append(char)
            }
        }
    }
    return builder.toString().take(maxLength)
}

fun sanitizeInt(text: String, maxLength: Int = 3): String = text.filter { it.isDigit() }.take(maxLength)

/** A weigh-in from text, or null when it's not a realistic body weight. */
fun parseWeightKg(text: String): Double? = parseDecimal(text)?.takeIf { it in BodyLimits.WEIGHT_KG }
