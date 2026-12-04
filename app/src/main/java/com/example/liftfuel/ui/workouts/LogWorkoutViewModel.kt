package com.example.liftfuel.ui.workouts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.liftfuel.data.auth.SessionRepository
import com.example.liftfuel.data.local.entity.Exercise
import com.example.liftfuel.data.local.entity.isCardio
import com.example.liftfuel.data.repository.LoggedExercise
import com.example.liftfuel.data.repository.RecommendationRepository
import com.example.liftfuel.data.repository.WorkoutRepository
import com.example.liftfuel.domain.workout.ExerciseMatcher
import com.example.liftfuel.domain.workout.ParsedEntry
import com.example.liftfuel.domain.workout.ParsedSet
import com.example.liftfuel.domain.workout.WorkoutAiParser
import com.example.liftfuel.domain.workout.WorkoutTextParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Clock
import java.time.LocalDate

/**
 * "Log workout" sheet: type or dictate what you did → check the recognised cards → save.
 * With a Gemini key the text goes to the AI first ([ai]), so any writing style works; without a key,
 * offline, or when the AI doesn't answer in time, the phone's own [WorkoutTextParser] recognises it.
 */
class LogWorkoutViewModel(
    private val session: SessionRepository,
    private val workouts: WorkoutRepository,
    private val recommendations: RecommendationRepository,
    private val clock: Clock,
    private val ai: WorkoutAiParser? = null,
) : ViewModel() {

    private val step = MutableStateFlow(LogStep.TYPE)
    private val date = MutableStateFlow(LocalDate.now(clock))
    private val targetSessionId = MutableStateFlow<Long?>(null)
    private val text = MutableStateFlow("")
    private val nothingRecognised = MutableStateFlow(false)
    private val drafts = MutableStateFlow<List<DraftEntry>>(emptyList())
    private val lastTimes = MutableStateFlow<Map<Long, List<ParsedSet>>>(emptyMap())
    private val isSaving = MutableStateFlow(false)
    private val isRecognising = MutableStateFlow(false)
    private val recognisedBy = MutableStateFlow<RecognisedBy?>(null)
    private var recognising: Job? = null
    private var nextKey = 0

    private val exercises: StateFlow<List<Exercise>> =
        workouts.observeExercises().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private var parser: Pair<List<Exercise>, WorkoutTextParser>? = null

    @OptIn(ExperimentalCoroutinesApi::class)
    private val appendTo = session.forCurrentUser<String?>(whenLoggedOut = null) { userId ->
        combine(date, targetSessionId) { day, target -> day to target }.flatMapLatest { (day, target) ->
            if (target != null) workouts.observeSession(userId, target) else workouts.observeLatestSessionOn(userId, day)
        }.map { it?.name }
    }

    private val history = session.forCurrentUser(whenLoggedOut = emptyList()) { workouts.observeWorkingSetHistory(it) }

    private val form = combine(step, date, text, nothingRecognised, drafts) { step, date, text, nothing, drafts ->
        Form(step, date, text, nothing, drafts)
    }

    private val status = combine(exercises, isSaving, isRecognising, recognisedBy) { exercises, saving, recognising, by ->
        Status(exercises, saving, recognising, by)
    }

    val uiState: StateFlow<LogWorkoutUiState> = combine(form, lastTimes, history, appendTo, status) {
            form, lastTimes, history, appendTo, status ->
        buildLogWorkoutUiState(
            step = form.step,
            date = form.date,
            today = LocalDate.now(clock),
            text = form.text,
            nothingRecognised = form.nothingRecognised,
            drafts = form.drafts,
            lastTimes = lastTimes,
            history = history,
            appendTo = appendTo,
            exercises = status.exercises,
            isSaving = status.isSaving,
            isRecognising = status.isRecognising,
            recognisedBy = status.recognisedBy,
            aiAvailable = ai != null,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LogWorkoutUiState(date = LocalDate.now(clock)))

    private data class Status(
        val exercises: List<Exercise>,
        val isSaving: Boolean,
        val isRecognising: Boolean,
        val recognisedBy: RecognisedBy?,
    )

    private data class Form(
        val step: LogStep,
        val date: LocalDate,
        val text: String,
        val nothingRecognised: Boolean,
        val drafts: List<DraftEntry>,
    )

    /**
     * Called when the sheet opens. [targetSessionId] adds to a specific workout ("Add exercises"
     * on its card); [dictated] is text from voice input, recognised straight away.
     */
    fun start(date: LocalDate, targetSessionId: Long? = null, dictated: String? = null) {
        val today = LocalDate.now(clock)
        this.date.value = if (date.isAfter(today)) today else date
        this.targetSessionId.value = targetSessionId
        step.value = LogStep.TYPE
        text.value = dictated.orEmpty()
        nothingRecognised.value = false
        drafts.value = emptyList()
        lastTimes.value = emptyMap()
        recognising?.cancel()
        isRecognising.value = false
        recognisedBy.value = null
        if (!dictated.isNullOrBlank()) recognise()
    }

    fun onTextChange(value: String) {
        text.value = value.take(MAX_TEXT)
        nothingRecognised.value = false
    }

    /** Example chips: add a line to the text. */
    fun addLine(line: String) = onTextChange(if (text.value.isBlank()) line else text.value.trimEnd() + "\n" + line)

    /** AI first when there is a key (a second or two), the offline parser otherwise or as the fallback. */
    fun recognise() {
        val note = text.value
        if (note.isBlank() || isRecognising.value) return
        val ai = ai
        if (ai == null) {
            show(recogniseOffline(note), RecognisedBy.OFFLINE)
            return
        }
        recognising = viewModelScope.launch {
            isRecognising.value = true
            // A separate job, so the timeout doesn't have to wait for a slow network read to finish.
            val request = viewModelScope.async { ai.parse(note, exercises.value) }
            val byAi = try {
                withTimeoutOrNull(AI_TIMEOUT_MS) { request.await() }
                    ?.filter { it.exercise != null || it.sets.isNotEmpty() }
            } catch (e: CancellationException) {
                request.cancel()
                throw e
            } catch (e: Exception) {
                null // no internet, quota, bad answer: the offline parser takes over
            } finally {
                isRecognising.value = false
            }
            if (request.isActive) request.cancel()
            if (!byAi.isNullOrEmpty()) {
                show(byAi, RecognisedBy.AI)
            } else {
                show(recogniseOffline(note), if (byAi == null) RecognisedBy.OFFLINE_AI_FAILED else RecognisedBy.OFFLINE)
            }
        }
    }

    private fun recogniseOffline(note: String): List<ParsedEntry> =
        parserFor(exercises.value).parse(note).filter { it.exercise != null || it.sets.isNotEmpty() }

    private fun show(entries: List<ParsedEntry>, by: RecognisedBy) {
        if (entries.isEmpty()) {
            nothingRecognised.value = true
            return
        }
        recognisedBy.value = by
        drafts.value = entries.map { DraftEntry(nextKey++, it.words, it.exercise, it.sets) }
        step.value = LogStep.REVIEW
        entries.mapNotNull { it.exercise?.id }.forEach(::loadLastTime)
    }

    fun backToText() {
        step.value = LogStep.TYPE
    }

    /** Switching between cardio and a strength exercise drops the numbers that don't fit the new one. */
    fun chooseExercise(key: Int, exercise: Exercise) {
        updateDraft(key) { draft ->
            val keepsNumbers = draft.sets.isEmpty() || draft.sets.all { it.isCardio } == exercise.isCardio
            draft.copy(exercise = exercise, sets = if (keepsNumbers) draft.sets else emptyList())
        }
        loadLastTime(exercise.id)
    }

    fun removeEntry(key: Int) {
        drafts.update { list -> list.filterNot { it.key == key } }
        if (drafts.value.isEmpty()) step.value = LogStep.TYPE
    }

    /** "+ Set": repeats the last set, or starts with 10 reps. Cardio has one bout, edited with [updateCardio]. */
    fun addSet(key: Int) = updateDraft(key) { draft ->
        if (draft.isCardio) draft else draft.copy(sets = draft.sets + (draft.sets.lastOrNull() ?: ParsedSet(weightKg = 0.0, reps = 10)))
    }

    /** Cardio time and distance; null [distanceKm] = not given. */
    fun updateCardio(key: Int, durationMin: Double, distanceKm: Double?) = updateDraft(key) { draft ->
        draft.copy(sets = listOf(ParsedSet.cardio(durationMin, distanceKm)))
    }

    fun updateSet(key: Int, index: Int, weightKg: Double, reps: Int) = updateDraft(key) { draft ->
        draft.copy(sets = draft.sets.mapIndexed { i, set -> if (i == index) ParsedSet(weightKg, reps) else set })
    }

    fun removeSet(key: Int, index: Int) = updateDraft(key) { draft ->
        draft.copy(sets = draft.sets.filterIndexed { i, _ -> i != index })
    }

    /** [newSessionName] is the localized name for a new workout (e.g. "Legs"). [onSaved] gets strength sets only. */
    fun save(newSessionName: String, onSaved: (exercises: Int, sets: Int) -> Unit) {
        val state = uiState.value
        val userId = session.currentUserId.value ?: return
        if (!state.canSave) return
        val logged = state.entries.map { ui ->
            LoggedExercise(exerciseId = ui.entry.exercise!!.id, sets = ui.entry.sets)
        }
        viewModelScope.launch {
            isSaving.value = true
            try {
                workouts.logWorkout(userId, state.date, logged, newSessionName, targetSessionId.value)
                onSaved(logged.size, state.setCount)
                // A good session may earn an "add weight" tip right away.
                runCatching { recommendations.refresh(userId) }
                text.value = ""
                drafts.value = emptyList()
                step.value = LogStep.TYPE
            } finally {
                isSaving.value = false
            }
        }
    }

    private fun updateDraft(key: Int, change: (DraftEntry) -> DraftEntry) =
        drafts.update { list -> list.map { if (it.key == key) change(it) else it } }

    private fun loadLastTime(exerciseId: Long) {
        val userId = session.currentUserId.value ?: return
        if (exerciseId in lastTimes.value) return
        viewModelScope.launch {
            val sets = workouts.lastSets(userId, exerciseId).map { ParsedSet(it.weightKg, it.reps, it.durationMin, it.distanceKm) }
            lastTimes.update { it + (exerciseId to sets) }
        }
    }

    private fun parserFor(list: List<Exercise>): WorkoutTextParser {
        parser?.let { (forList, cached) -> if (forList == list) return cached }
        return WorkoutTextParser(ExerciseMatcher(list)).also { parser = list to it }
    }

    private companion object {
        const val MAX_TEXT = 2_000

        /** Longer than this and the offline parser answers instead; nobody wants to wait at the gym. */
        const val AI_TIMEOUT_MS = 12_000L
    }
}
