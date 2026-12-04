package com.example.liftfuel.ui.workouts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.liftfuel.data.auth.SessionRepository
import com.example.liftfuel.data.local.entity.Exercise
import com.example.liftfuel.data.repository.LoggedExercise
import com.example.liftfuel.data.repository.RecommendationRepository
import com.example.liftfuel.data.repository.WorkoutRepository
import com.example.liftfuel.domain.workout.ExerciseMatcher
import com.example.liftfuel.domain.workout.ParsedSet
import com.example.liftfuel.domain.workout.WorkoutTextParser
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate

/**
 * "Log workout" sheet: type or dictate what you did → check the recognised cards → save.
 * Recognition runs on the phone (see [WorkoutTextParser]), so it works offline.
 */
class LogWorkoutViewModel(
    private val session: SessionRepository,
    private val workouts: WorkoutRepository,
    private val recommendations: RecommendationRepository,
    private val clock: Clock,
) : ViewModel() {

    private val step = MutableStateFlow(LogStep.TYPE)
    private val date = MutableStateFlow(LocalDate.now(clock))
    private val targetSessionId = MutableStateFlow<Long?>(null)
    private val text = MutableStateFlow("")
    private val nothingRecognised = MutableStateFlow(false)
    private val drafts = MutableStateFlow<List<DraftEntry>>(emptyList())
    private val lastTimes = MutableStateFlow<Map<Long, List<ParsedSet>>>(emptyMap())
    private val isSaving = MutableStateFlow(false)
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

    val uiState: StateFlow<LogWorkoutUiState> = combine(form, lastTimes, history, appendTo, combine(exercises, isSaving) { e, s -> e to s }) {
            form, lastTimes, history, appendTo, (exercises, saving) ->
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
            exercises = exercises,
            isSaving = saving,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LogWorkoutUiState(date = LocalDate.now(clock)))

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
        if (!dictated.isNullOrBlank()) recognise()
    }

    fun onTextChange(value: String) {
        text.value = value.take(MAX_TEXT)
        nothingRecognised.value = false
    }

    /** Example chips: add a line to the text. */
    fun addLine(line: String) = onTextChange(if (text.value.isBlank()) line else text.value.trimEnd() + "\n" + line)

    fun recognise() {
        val entries = parserFor(exercises.value).parse(text.value)
            .filter { it.exercise != null || it.sets.isNotEmpty() }
        if (entries.isEmpty()) {
            nothingRecognised.value = true
            return
        }
        drafts.value = entries.map { DraftEntry(nextKey++, it.words, it.exercise, it.sets) }
        step.value = LogStep.REVIEW
        entries.mapNotNull { it.exercise?.id }.forEach(::loadLastTime)
    }

    fun backToText() {
        step.value = LogStep.TYPE
    }

    fun chooseExercise(key: Int, exercise: Exercise) {
        updateDraft(key) { it.copy(exercise = exercise) }
        loadLastTime(exercise.id)
    }

    fun removeEntry(key: Int) {
        drafts.update { list -> list.filterNot { it.key == key } }
        if (drafts.value.isEmpty()) step.value = LogStep.TYPE
    }

    /** "+ Set": repeats the last set, or starts with 10 reps. */
    fun addSet(key: Int) = updateDraft(key) { draft ->
        draft.copy(sets = draft.sets + (draft.sets.lastOrNull() ?: ParsedSet(weightKg = 0.0, reps = 10)))
    }

    fun updateSet(key: Int, index: Int, weightKg: Double, reps: Int) = updateDraft(key) { draft ->
        draft.copy(sets = draft.sets.mapIndexed { i, set -> if (i == index) ParsedSet(weightKg, reps) else set })
    }

    fun removeSet(key: Int, index: Int) = updateDraft(key) { draft ->
        draft.copy(sets = draft.sets.filterIndexed { i, _ -> i != index })
    }

    /** [newSessionName] is the localized name for a new workout (e.g. "Legs"). */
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
                onSaved(logged.size, logged.sumOf { it.sets.size })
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
            val sets = workouts.lastSets(userId, exerciseId).map { ParsedSet(it.weightKg, it.reps) }
            lastTimes.update { it + (exerciseId to sets) }
        }
    }

    private fun parserFor(list: List<Exercise>): WorkoutTextParser {
        parser?.let { (forList, cached) -> if (forList == list) return cached }
        return WorkoutTextParser(ExerciseMatcher(list)).also { parser = list to it }
    }

    private companion object {
        const val MAX_TEXT = 2_000
    }
}
