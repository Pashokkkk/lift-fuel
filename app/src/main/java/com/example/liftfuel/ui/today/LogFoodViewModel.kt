package com.example.liftfuel.ui.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.liftfuel.data.auth.SessionRepository
import com.example.liftfuel.data.local.entity.EntrySource
import com.example.liftfuel.data.local.entity.Food
import com.example.liftfuel.data.local.entity.MealType
import com.example.liftfuel.data.repository.DiaryRepository
import com.example.liftfuel.data.repository.MealItem
import com.example.liftfuel.domain.food.FoodAiParser
import com.example.liftfuel.domain.food.FoodMatcher
import com.example.liftfuel.domain.food.FoodPhraseParser
import com.example.liftfuel.domain.food.RecognisedMeal
import com.example.liftfuel.domain.food.toRecognisedMeal
import com.example.liftfuel.ui.common.mealTypeFor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Clock
import java.time.LocalDate
import java.time.LocalTime

/**
 * "Log food by voice": say or type a meal ("200 г курки, рис і салат") → check the recognised foods → add
 * them all to the diary. The offline [FoodPhraseParser] answers instantly while typing; with a Gemini key,
 * dictated text (and "Recognise with AI") goes to the AI, which understands any wording and estimates dishes
 * the food table doesn't have. If the AI can't answer in time, the offline result stays.
 */
class LogFoodViewModel(
    private val session: SessionRepository,
    private val diary: DiaryRepository,
    private val clock: Clock,
    private val ai: FoodAiParser? = null,
) : ViewModel() {

    private val date = MutableStateFlow(LocalDate.now(clock))
    private val text = MutableStateFlow("")
    private val edits = MutableStateFlow<Map<String, FoodItemEdit>>(emptyMap())
    private val chosenMealType = MutableStateFlow<MealType?>(null)
    private val isSaving = MutableStateFlow(false)
    private val foods = MutableStateFlow<List<Food>?>(null)

    /** The AI's result together with the exact text it was for; a changed text goes back to the offline parser. */
    private val aiResult = MutableStateFlow<Pair<String, RecognisedMeal>?>(null)
    private val aiFailedFor = MutableStateFlow<String?>(null)
    private val isRecognising = MutableStateFlow(false)
    private var aiJob: Job? = null
    private var parser: Pair<List<Food>, FoodPhraseParser>? = null

    private val input = combine(date, text, edits, chosenMealType) { date, text, edits, meal -> Input(date, text, edits, meal) }
    private val aiState = combine(aiResult, aiFailedFor, isRecognising) { result, failedFor, recognising ->
        AiState(result, failedFor, recognising)
    }

    val uiState: StateFlow<LogFoodUiState> = combine(input, foods, isSaving, aiState) { input, foods, saving, aiState ->
        val byAi = aiState.result?.takeIf { it.first == input.text }?.second
        val recognised = byAi ?: foods?.let { parserFor(it).parse(input.text).toRecognisedMeal() }
        buildLogFoodUiState(
            date = input.date,
            text = input.text,
            recognised = recognised,
            edits = input.edits,
            chosenMealType = input.meal,
            defaultMealType = mealTypeFor(LocalTime.now(clock)),
            isSaving = saving,
            byAi = byAi != null,
            aiFailed = aiState.failedFor == input.text,
            aiAvailable = ai != null,
            isRecognising = aiState.isRecognising,
        )
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LogFoodUiState(date = LocalDate.now(clock)))

    /** Opens the sheet for [day]; [dictated] is what the voice input heard, if it was used. */
    fun start(day: LocalDate, dictated: String? = null) {
        aiJob?.cancel()
        isRecognising.value = false
        aiResult.value = null
        aiFailedFor.value = null
        date.value = day
        text.value = dictated?.trim().orEmpty()
        edits.value = emptyMap()
        chosenMealType.value = null
        // Reload every time: foods found by barcode since the last time are matched too.
        viewModelScope.launch {
            foods.value = diary.allFoods()
            if (!dictated.isNullOrBlank()) askAi()
        }
    }

    fun onTextChange(value: String) {
        text.value = value
    }

    /** More dictation while the sheet is open: added after what is already there, then recognised again. */
    fun appendDictation(spoken: String) {
        val addition = spoken.trim()
        if (addition.isEmpty()) return
        text.update { current -> if (current.isBlank()) addition else current.trimEnd().trimEnd(',') + ", " + addition }
        askAi()
    }

    /** Sends the note to the AI (dictation does this by itself; typed text by the "Recognise with AI" button). */
    fun askAi() {
        val ai = ai ?: return
        val note = text.value
        if (note.isBlank()) return
        aiJob?.cancel()
        aiJob = viewModelScope.launch {
            isRecognising.value = true
            val list = foods.value ?: diary.allFoods().also { foods.value = it }
            // A separate job, so the timeout doesn't have to wait for a slow network read to finish.
            val request = viewModelScope.async { ai.parse(note, list) }
            val result = try {
                withTimeoutOrNull(AI_TIMEOUT_MS) { request.await() }
            } catch (e: CancellationException) {
                request.cancel()
                throw e
            } catch (e: Exception) {
                null // no internet, quota, bad answer: the offline result stays
            } finally {
                isRecognising.value = false
            }
            if (request.isActive) request.cancel()
            if (result != null && result.items.isNotEmpty()) {
                aiResult.value = note to result
            } else {
                aiFailedFor.value = note
            }
        }
    }

    fun setMealType(type: MealType) {
        chosenMealType.value = type
    }

    fun setGrams(key: String, grams: Double) {
        if (grams <= 0) return
        edits.update { it + (key to (it[key] ?: FoodItemEdit()).copy(grams = grams)) }
    }

    fun remove(key: String) {
        edits.update { it + (key to FoodItemEdit(removed = true)) }
    }

    /** Adds every recognised food to the diary; [onSaved] gets how many were added. */
    fun save(onSaved: (Int) -> Unit) {
        val userId = session.currentUserId.value ?: return
        val state = uiState.value
        val items = state.readyItems.mapNotNull { item ->
            val grams = item.grams ?: return@mapNotNull null
            val food = item.food
            val nutrition = item.nutrition
            when {
                food != null -> MealItem.Catalog(food, grams)
                item.estimateName != null && nutrition != null -> MealItem.Estimated(item.estimateName, grams, nutrition)
                else -> null
            }
        }
        if (items.isEmpty() || isSaving.value) return
        viewModelScope.launch {
            isSaving.value = true
            try {
                val count = diary.addMealItems(userId, items, state.mealType, state.date, EntrySource.VOICE)
                onSaved(count)
            } finally {
                isSaving.value = false
            }
        }
    }

    private fun parserFor(list: List<Food>): FoodPhraseParser {
        parser?.let { (forList, cached) -> if (forList == list) return cached }
        return FoodPhraseParser(FoodMatcher(list)).also { parser = list to it }
    }

    private data class Input(
        val date: LocalDate,
        val text: String,
        val edits: Map<String, FoodItemEdit>,
        val meal: MealType?,
    )

    private data class AiState(
        val result: Pair<String, RecognisedMeal>?,
        val failedFor: String?,
        val isRecognising: Boolean,
    )

    private companion object {
        /** Longer than this and the offline result stays; a meal shouldn't take long to log. */
        const val AI_TIMEOUT_MS = 15_000L
    }
}
