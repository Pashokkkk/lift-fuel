package com.example.liftfuel.domain.photo

import com.example.liftfuel.data.local.entity.Confidence
import kotlinx.coroutines.delay
import java.io.IOException
import kotlin.math.roundToInt

/** One food found on the plate, with nutrition for the whole estimated portion. */
data class DetectedFood(
    val name: String,
    val grams: Double,
    val kcal: Double,
    val proteinG: Double,
    val carbsG: Double,
    val fatG: Double,
    val confidence: Confidence,
)

data class PhotoResult(
    val items: List<DetectedFood>,
    val overallConfidence: Confidence,
    /** Caveats, e.g. "oil and sauces are not visible". */
    val notes: String?,
    /** Which model answered ("demo" for the offline analyzer). */
    val modelName: String,
)

/** The service is busy or unreachable: keep the photo and try again later. */
class AnalyzerUnavailableException(message: String, cause: Throwable? = null) : IOException(message, cause)

/** The request itself is wrong (bad key, unsupported region…): retrying won't help. */
class AnalyzerRejectedException(message: String) : Exception(message)

/**
 * Recognises foods on a meal photo. The app uses Gemini when an API key is configured and
 * [FakeMealPhotoAnalyzer] otherwise, so the whole flow also works offline in a demo.
 */
interface MealPhotoAnalyzer {
    /** [language] is "uk" or "en": the language for food names. */
    suspend fun analyze(jpeg: ByteArray, language: String): PhotoResult
}

/** Changing the portion scales calories and macros in proportion. */
fun DetectedFood.withGrams(newGrams: Double): DetectedFood {
    if (grams <= 0.0) return copy(grams = newGrams)
    val factor = newGrams / grams
    return copy(
        grams = newGrams,
        kcal = (kcal * factor).round1(),
        proteinG = (proteinG * factor).round1(),
        carbsG = (carbsG * factor).round1(),
        fatG = (fatG * factor).round1(),
    )
}

private fun Double.round1(): Double = (this * 10).roundToInt() / 10.0

/**
 * Offline stand-in for the AI: picks one of a few realistic plates from the photo's bytes,
 * so the same photo always gives the same result. Clearly marked as "demo" in the UI.
 */
class FakeMealPhotoAnalyzer(private val delayMs: Long = 1_200) : MealPhotoAnalyzer {

    private class Plate(val items: List<Pair<String, String>>, val portions: List<DetectedFood>)

    private fun food(grams: Double, kcal: Double, p: Double, c: Double, f: Double, confidence: Confidence) =
        DetectedFood("", grams, kcal, p, c, f, confidence)

    private val plates = listOf(
        Plate(
            listOf("Grilled chicken breast" to "Куряча грудка гриль", "Boiled rice" to "Варений рис", "Cucumber and tomato salad" to "Салат з огірків і помідорів"),
            listOf(
                food(150.0, 248.0, 46.5, 0.0, 5.4, Confidence.HIGH),
                food(180.0, 234.0, 4.9, 50.4, 0.5, Confidence.MEDIUM),
                food(120.0, 22.0, 1.0, 4.3, 0.2, Confidence.MEDIUM),
            ),
        ),
        Plate(
            listOf("Oatmeal with milk" to "Вівсянка на молоці", "Banana" to "Банан", "Walnuts" to "Волоські горіхи"),
            listOf(
                food(250.0, 255.0, 9.5, 37.5, 7.0, Confidence.MEDIUM),
                food(100.0, 89.0, 1.1, 22.8, 0.3, Confidence.HIGH),
                food(15.0, 98.0, 2.3, 2.1, 9.8, Confidence.LOW),
            ),
        ),
        Plate(
            listOf("Spaghetti bolognese" to "Спагеті болоньєзе", "Parmesan" to "Пармезан"),
            listOf(
                food(350.0, 525.0, 28.0, 63.0, 17.5, Confidence.MEDIUM),
                food(10.0, 39.0, 3.6, 0.0, 2.6, Confidence.LOW),
            ),
        ),
        Plate(
            listOf("Fried eggs" to "Яєчня", "Whole-grain toast" to "Цільнозерновий тост", "Avocado" to "Авокадо"),
            listOf(
                food(110.0, 196.0, 13.6, 0.9, 15.3, Confidence.HIGH),
                food(60.0, 148.0, 7.8, 24.6, 2.0, Confidence.MEDIUM),
                food(70.0, 112.0, 1.4, 6.0, 10.3, Confidence.MEDIUM),
            ),
        ),
        Plate(
            listOf("Greek yogurt" to "Грецький йогурт", "Berries" to "Ягоди", "Granola" to "Гранола"),
            listOf(
                food(200.0, 118.0, 20.0, 7.2, 0.8, Confidence.HIGH),
                food(80.0, 38.0, 0.6, 9.2, 0.2, Confidence.MEDIUM),
                food(40.0, 188.0, 4.0, 25.6, 7.6, Confidence.LOW),
            ),
        ),
    )

    override suspend fun analyze(jpeg: ByteArray, language: String): PhotoResult {
        if (jpeg.isEmpty()) throw AnalyzerRejectedException("empty photo")
        delay(delayMs)
        val plate = plates[Math.floorMod(jpeg.contentHashCode(), plates.size)]
        val items = plate.portions.mapIndexed { i, portion ->
            val (en, uk) = plate.items[i]
            portion.copy(name = if (language == "uk") uk else en)
        }
        return PhotoResult(
            items = items,
            overallConfidence = Confidence.MEDIUM,
            notes = null,
            modelName = MODEL_NAME,
        )
    }

    companion object {
        const val MODEL_NAME = "demo"
    }
}
