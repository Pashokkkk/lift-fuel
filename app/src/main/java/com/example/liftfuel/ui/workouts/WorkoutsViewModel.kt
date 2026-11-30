package com.example.liftfuel.ui.workouts

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.liftfuel.data.repository.WorkoutRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/** Workouts tab: one week at a time, with the chosen day's workouts and records. */
class WorkoutsViewModel(
    private val workouts: WorkoutRepository,
    private val clock: Clock,
) : ViewModel() {

    private val weekStart = MutableStateFlow(mondayOf(LocalDate.now(clock)))
    private val selectedDate = MutableStateFlow<LocalDate?>(LocalDate.now(clock))

    @OptIn(ExperimentalCoroutinesApi::class)
    private val sessions = weekStart.flatMapLatest { workouts.observeSessionsBetween(it, it.plusDays(6)) }

    val uiState: StateFlow<WorkoutsUiState> = combine(
        weekStart,
        selectedDate,
        sessions,
        workouts.observeWorkingSetHistory(),
    ) { start, selected, sessions, history ->
        buildWorkoutsUiState(start, LocalDate.now(clock), selected, sessions, history)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = WorkoutsUiState(weekStart = weekStart.value, today = LocalDate.now(clock)),
    )

    fun previousWeek() = changeWeek(-1)

    fun nextWeek() = changeWeek(+1)

    /** Tapping the selected day again closes its card. */
    fun selectDay(date: LocalDate) = selectedDate.update { if (it == date) null else date }

    fun clearSelection() {
        selectedDate.value = null
    }

    fun deleteSession(sessionId: Long) {
        viewModelScope.launch { workouts.deleteSession(sessionId) }
    }

    private fun changeWeek(weeks: Long) {
        weekStart.update { it.plusWeeks(weeks) }
        val today = LocalDate.now(clock)
        // Keep today selected when coming back to the current week; otherwise show the hint.
        selectedDate.value = if (mondayOf(today) == weekStart.value) today else null
    }

    private fun mondayOf(date: LocalDate): LocalDate = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
}
