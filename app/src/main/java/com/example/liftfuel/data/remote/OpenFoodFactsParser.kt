package com.example.liftfuel.data.remote

import com.example.liftfuel.data.local.entity.Food
import com.example.liftfuel.data.local.entity.FoodCategory
import com.example.liftfuel.data.local.entity.FoodSource
import org.json.JSONObject
import java.time.Instant
import kotlin.math.roundToInt

/** Barcodes as printed on packs: EAN-8, UPC-A (12), EAN-13, GTIN-14. */
object Barcodes {
    /** Digits only, or null when it can't be a product barcode. */
    fun normalize(raw: String): String? = raw.filter { !it.isWhitespace() && it != '-' }
        .takeIf { code -> code.all { it.isDigit() } && code.length in 8..14 }

    /** Codes to try at Open Food Facts: it often keeps a 12-digit UPC-A as a 13-digit EAN with a leading 0. */
    fun lookupCandidates(code: String): List<String> = if (code.length == 12) listOf(code, "0$code") else listOf(code)
}

/**
 * Turns an Open Food Facts product into a [Food] (per 100 g). The data is crowdsourced, so
 * anything that doesn't look like real nutrition (no energy, more than 100 g of macros
 * in 100 g…) is rejected rather than saved.
 */
object OpenFoodFactsParser {

    private const val KJ_PER_KCAL = 4.184

    fun parse(json: String, barcode: String, preferUkrainian: Boolean, now: Instant): Food? {
        val root = JSONObject(json)
        if (root.optInt("status", 0) != 1) return null
        val product = root.optJSONObject("product") ?: return null
        val n = product.optJSONObject("nutriments") ?: return null

        val kcal = number(n, "energy-kcal_100g")
            ?: number(n, "energy-kj_100g")?.div(KJ_PER_KCAL)
            ?: number(n, "energy_100g")?.div(KJ_PER_KCAL)
            ?: return null
        val protein = number(n, "proteins_100g")
        val carbs = number(n, "carbohydrates_100g")
        val fat = number(n, "fat_100g")
        if (protein == null && carbs == null && fat == null) return null
        val p = protein ?: 0.0
        val c = carbs ?: 0.0
        val f = fat ?: 0.0
        if (kcal > 950 || p > 100 || c > 100 || f > 100 || p + c + f > 105) return null

        val name = listOfNotNull(
            if (preferUkrainian) text(product, "product_name_uk") else null,
            text(product, "product_name_en"),
            text(product, "product_name"),
            text(product, "generic_name"),
        ).firstOrNull()
        val brand = text(product, "brands")?.split(',')?.firstOrNull()?.trim()?.takeIf { it.isNotEmpty() }

        val servingUnit = text(product, "serving_quantity_unit")?.lowercase() ?: "g"
        val serving = number(product, "serving_quantity")?.takeIf { servingUnit == "g" && it in 1.0..2000.0 }

        return Food(
            name = (name ?: brand ?: "#$barcode").take(80),
            brand = brand?.take(40),
            barcode = barcode,
            category = categoryOf(product),
            kcalPer100g = kcal.round1(),
            proteinPer100g = p.round1(),
            carbsPer100g = c.round1(),
            fatPer100g = f.round1(),
            fiberPer100g = number(n, "fiber_100g")?.takeIf { it <= 100 }?.round1(),
            servingSizeG = serving?.round1(),
            servingLabel = text(product, "serving_size")?.take(40),
            source = FoodSource.OPEN_FOOD_FACTS,
            externalId = text(product, "code") ?: barcode,
            createdAt = now,
        )
    }

    /** First matching Open Food Facts category tag; packaged food without a known tag counts as a snack. */
    private fun categoryOf(product: JSONObject): FoodCategory {
        val tags = product.optJSONArray("categories_tags") ?: return FoodCategory.SNACKS_SWEETS
        val list = (0 until tags.length()).map { tags.optString(it) }.toSet()
        return CATEGORY_TAGS.firstOrNull { (tagList, _) -> tagList.any { it in list } }?.second ?: FoodCategory.SNACKS_SWEETS
    }

    private val CATEGORY_TAGS: List<Pair<List<String>, FoodCategory>> = listOf(
        listOf("en:dietary-supplements", "en:protein-powders", "en:bodybuilding-supplements") to FoodCategory.SUPPLEMENTS,
        listOf("en:beverages", "en:waters") to FoodCategory.DRINKS,
        listOf("en:dairies", "en:yogurts", "en:cheeses", "en:eggs", "en:milks") to FoodCategory.DAIRY_EGGS,
        listOf("en:meats", "en:poultries", "en:fishes", "en:seafood") to FoodCategory.MEAT_FISH,
        listOf("en:meals", "en:prepared-meals") to FoodCategory.READY_MEALS,
        listOf("en:breads", "en:breakfast-cereals", "en:pastas", "en:rices", "en:cereals-and-potatoes") to FoodCategory.GRAINS_BREAD,
        listOf("en:legumes", "en:nuts") to FoodCategory.LEGUMES_NUTS,
        listOf("en:fruits", "en:fruits-based-foods") to FoodCategory.FRUIT,
        listOf("en:vegetables", "en:vegetables-based-foods") to FoodCategory.VEGETABLES,
        listOf("en:fats", "en:vegetable-oils") to FoodCategory.FATS_OILS,
        listOf("en:sauces", "en:condiments") to FoodCategory.SAUCES,
    )

    /** A non-negative number (Open Food Facts sometimes sends numbers as strings). */
    private fun number(json: JSONObject, key: String): Double? {
        if (!json.has(key) || json.isNull(key)) return null
        return json.optDouble(key).takeIf { !it.isNaN() && it >= 0 }
    }

    /** Trimmed text, or null; checks isNull first because Android's optString turns null into "null". */
    private fun text(json: JSONObject, key: String): String? {
        if (!json.has(key) || json.isNull(key)) return null
        return json.optString(key).trim().takeIf { it.isNotEmpty() }
    }

    private fun Double.round1(): Double = (this * 10).roundToInt() / 10.0
}
