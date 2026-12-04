package com.example.liftfuel.data.remote

import com.example.liftfuel.data.local.entity.FoodCategory
import com.example.liftfuel.data.local.entity.FoodSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

/** Responses shaped like Open Food Facts API v2 (`/api/v2/product/{code}.json?fields=…`). */
class OpenFoodFactsParserTest {

    private val now = Instant.parse("2026-12-01T12:00:00Z")
    private val code = "3017620422003"

    private fun response(product: String, status: Int = 1) =
        """{"code":"$code","product":{$product},"status":$status,"status_verbose":"product found"}"""

    private val spread = """
        "code":"$code",
        "product_name":"Nutella",
        "product_name_en":"Nutella hazelnut spread",
        "product_name_uk":"Нутелла",
        "brands":"Ferrero, Nutella",
        "serving_quantity":"15",
        "serving_size":"15 g",
        "categories_tags":["en:breakfasts","en:spreads","en:sweet-spreads"],
        "nutriments":{"energy-kcal_100g":539,"energy-kj_100g":2252,"proteins_100g":6.3,
            "carbohydrates_100g":57.5,"fat_100g":30.9,"fiber_100g":"0","salt_100g":0.107}
    """

    private fun parse(json: String, ukrainian: Boolean = false) = OpenFoodFactsParser.parse(json, code, ukrainian, now)

    @Test
    fun readsAPackagedFood() {
        val food = parse(response(spread))!!
        assertEquals("Nutella hazelnut spread", food.name)
        assertEquals("Ferrero", food.brand)
        assertEquals(code, food.barcode)
        assertEquals(539.0, food.kcalPer100g, 0.0)
        assertEquals(6.3, food.proteinPer100g, 0.0)
        assertEquals(57.5, food.carbsPer100g, 0.0)
        assertEquals(30.9, food.fatPer100g, 0.0)
        assertEquals(0.0, food.fiberPer100g!!, 0.0)
        // Numbers sent as strings still work.
        assertEquals(15.0, food.servingSizeG!!, 0.0)
        assertEquals("15 g", food.servingLabel)
        assertEquals(FoodSource.OPEN_FOOD_FACTS, food.source)
        assertEquals(FoodCategory.SNACKS_SWEETS, food.category)
    }

    @Test
    fun ukrainianNameWhenTheAppIsInUkrainian() {
        assertEquals("Нутелла", parse(response(spread), ukrainian = true)!!.name)
        val noEnglish = spread.replace("\"product_name_en\":\"Nutella hazelnut spread\",", "")
        assertEquals("Nutella", parse(response(noEnglish))!!.name)
        // A null name falls back to the brand.
        val noNames = """"product_name":null,"brands":"Danone","nutriments":{"energy-kcal_100g":59,"proteins_100g":10,"carbohydrates_100g":3.6,"fat_100g":0.4}"""
        assertEquals("Danone", parse(response(noNames))!!.name)
    }

    @Test
    fun energyInKilojoulesOnly() {
        val kj = """"product_name":"Oats","nutriments":{"energy-kj_100g":1580,"proteins_100g":13,"carbohydrates_100g":60,"fat_100g":7}"""
        assertEquals(377.6, parse(response(kj))!!.kcalPer100g, 0.05)
    }

    @Test
    fun categoryFromTags() {
        val yogurt = """"product_name":"Greek yogurt","categories_tags":["en:dairies","en:fermented-foods","en:yogurts"],
            "nutriments":{"energy-kcal_100g":59,"proteins_100g":10,"carbohydrates_100g":3.6,"fat_100g":0.4}"""
        assertEquals(FoodCategory.DAIRY_EGGS, parse(response(yogurt))!!.category)
    }

    @Test
    fun rejectsMissingOrImpossibleData() {
        assertNull(parse("""{"code":"$code","status":0,"status_verbose":"product not found"}"""))
        assertNull(parse(response(""""product_name":"No nutrition"""")))
        assertNull(parse(response(""""product_name":"Energy only","nutriments":{"energy-kcal_100g":100}""")))
        assertNull(parse(response(""""product_name":"Bad","nutriments":{"energy-kcal_100g":500,"proteins_100g":10,"carbohydrates_100g":60,"fat_100g":150}""")))
        assertNull(parse(response(""""product_name":"No energy","nutriments":{"proteins_100g":10,"carbohydrates_100g":60,"fat_100g":5}""")))
        // A serving in millilitres isn't used as grams.
        val ml = spread.replace("\"serving_quantity\":\"15\",", "\"serving_quantity\":250,\"serving_quantity_unit\":\"ml\",")
        assertNull(parse(response(ml))!!.servingSizeG)
    }

    @Test
    fun barcodeRules() {
        assertEquals(code, Barcodes.normalize(" 3017-6204 22003 "))
        assertEquals("96385074", Barcodes.normalize("96385074"))
        assertNull(Barcodes.normalize("123"))
        assertNull(Barcodes.normalize("abc12345678"))
        assertNull(Barcodes.normalize("123456789012345"))
        assertEquals(listOf("036000291452", "0036000291452"), Barcodes.lookupCandidates("036000291452"))
        assertEquals(listOf(code), Barcodes.lookupCandidates(code))
    }
}
