package com.example.liftfuel.domain.food

import com.example.liftfuel.data.local.entity.MealType
import com.example.liftfuel.data.seed.FoodSeed
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class FoodPhraseParserTest {

    private val foods = FoodSeed.foods(Instant.EPOCH)
    private val parser = FoodPhraseParser(FoodMatcher(foods))

    private fun parse(text: String) = parser.parse(text)
    private fun names(text: String) = parse(text).items.map { it.food?.name }
    private fun grams(text: String) = parse(text).items.map { it.grams }

    @Test
    fun `every built-in food has a Ukrainian name and every name entry is a real food`() {
        val seedNames = foods.map { it.name }.toSet()
        assertEquals(emptySet<String>(), seedNames - FoodNames.builtIn.keys)
        assertEquals(emptySet<String>(), FoodNames.builtIn.keys - seedNames)
    }

    @Test
    fun `Ukrainian meal with amounts, commas and і`() {
        val result = parse("200 г курячої грудки, 150 грам рису і банан на обід")
        assertEquals(listOf("Chicken breast, cooked", "White rice, cooked", "Banana"), result.items.map { it.food?.name })
        assertEquals(200.0, result.items[0].grams!!, 0.0)
        assertEquals(150.0, result.items[1].grams!!, 0.0)
        assertEquals(foods.first { it.name == "Banana" }.servingSizeG, result.items[2].grams)
        assertEquals(MealType.LUNCH, result.mealType)
    }

    @Test
    fun `foods follow each other without і when a new amount starts`() {
        assertEquals(listOf("Chicken breast, cooked", "Buckwheat, cooked"), names("200 грам курки 150 грам гречки"))
        assertEquals(listOf(200.0, 150.0), grams("курка 200 г гречка 150 г"))
    }

    @Test
    fun `pieces, halves, cups and spoons`() {
        val egg = foods.first { it.name == "Egg, whole, boiled" }.servingSizeG!!
        assertEquals(listOf(2 * egg), grams("2 яйця"))
        assertEquals(listOf(3 * egg), grams("три яйця"))
        val banana = foods.first { it.name == "Banana" }.servingSizeG!!
        assertEquals(listOf(banana / 2), grams("пів банана"))
        assertEquals(listOf(250.0), grams("склянка кефіру"))
        assertEquals(listOf("Kefir 2.5%"), names("склянка кефіру"))
        assertEquals(listOf(15.0), grams("ложка меду"))
        assertEquals(listOf(5.0), grams("чайна ложка цукру"))
        assertEquals(listOf(1500.0), grams("1,5 кг кавуна"))
        assertEquals(listOf(120.0), grams("банан 120"))
    }

    @Test
    fun `з splits two foods unless the catalog has the combination`() {
        assertEquals(listOf("Buckwheat, cooked", "Chicken breast, cooked"), names("гречка з куркою"))
        assertEquals(listOf("White rice, cooked", "Chicken breast, cooked"), names("200 г рису з куркою"))
        assertEquals(listOf("Latte, semi-skimmed milk"), names("кава з молоком"))
        assertEquals(listOf("Varenyky with potato"), names("вареники з картоплею"))
        assertEquals(listOf("Omelette with cheese"), names("омлет з сиром"))
        assertEquals(listOf("Chicken curry with rice"), names("курка карі з рисом"))
        assertEquals(listOf("Chicken curry with rice"), names("chicken curry with rice"))
        assertEquals(listOf("Syrnyky (cottage cheese pancakes)", "Sour cream 15%"), names("сирники зі сметаною"))
        // The same food on both sides is one food with the amount that was said.
        val egg = foods.first { it.name == "Egg, whole, boiled" }.servingSizeG!!
        assertEquals(listOf(2 * egg), grams("яєчня з двох яєць"))
    }

    @Test
    fun `inflected and colloquial Ukrainian words`() {
        assertEquals(listOf("Cottage cheese"), names("сир 5%"))
        assertEquals(listOf("Chicken breast, raw"), names("сира куряча грудка"))
        assertEquals(listOf("Syrnyky (cottage cheese pancakes)"), names("сирники"))
        assertEquals(listOf("Oats, rolled"), names("вівсянка"))
        assertEquals(listOf("Porridge made with water"), names("вівсянка на воді"))
        assertEquals(listOf("Protein bar"), names("протеїновий батончик"))
        assertEquals(listOf("Whey protein powder"), names("протеїн"))
        assertEquals(listOf("Rice cakes"), names("рисові хлібці"))
        assertEquals(listOf("Watermelon"), names("кавун"))
        assertEquals(listOf("Coffee, black"), names("кава"))
        assertEquals(listOf("Borscht"), names("тарілка борщу"))
        assertEquals(foods.first { it.name == "Borscht" }.servingSizeG, grams("тарілка борщу").single())
    }

    @Test
    fun `English phrases`() {
        val result = parse("2 eggs, a slice of wholemeal bread and 150 g greek yogurt for breakfast")
        assertEquals(listOf("Egg, whole, boiled", "Wholemeal bread", "Greek yogurt 0% fat"), result.items.map { it.food?.name })
        assertEquals(MealType.BREAKFAST, result.mealType)
        assertEquals(listOf("Peanut butter"), names("peanut butter"))
        assertEquals(listOf("Peanuts, roasted"), names("peanuts"))
        assertEquals(listOf("Prawns, cooked"), names("shrimp"))
    }

    @Test
    fun `unknown words stay as an unmatched item so the user can fix them`() {
        val item = parse("300 г чогось незрозумілого").items.single()
        assertNull(item.food)
        assertEquals(300.0, item.grams!!, 0.0)
        val noAmount = parse("щось дивне").items.single()
        assertNull(noAmount.grams)
    }

    @Test
    fun `search finds built-in foods by Ukrainian words while typing`() {
        assertTrue("Chicken breast, cooked" in FoodNames.search("кур"))
        assertTrue("Chicken breast, cooked" in FoodNames.search("куряча грудка"))
        assertEquals("Buckwheat, cooked", FoodNames.search("гречка").first())
        assertTrue("Prawns, cooked" in FoodNames.search("shrimp"))
        assertTrue(FoodNames.search("кава").contains("Coffee, black"))
        assertTrue("Watermelon" !in FoodNames.search("кава"))
    }
}
