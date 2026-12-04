package com.example.liftfuel.ui.workouts

import kotlinx.coroutines.flow.flowOf
import com.example.liftfuel.data.repository.ProfileRepository
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.liftfuel.data.auth.SessionRepository
import com.example.liftfuel.data.repository.RecommendationRepository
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
    private val session: SessionRepository,
    private val workouts: WorkoutRepository,
    private val recommendations: RecommendationRepository,
    private val clock: Clock,
    /** For the latest weigh-in, which the calories-burned estimate needs. */
    private val profiles: ProfileRepository? = null,
) : ViewModel() {

    private val weekStart = MutableStateFlow(mondayOf(LocalDate.now(clock)))
    private val selectedDate = MutableStateFlow<LocalDate?>(LocalDate.now(clock))

    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<WorkoutsUiState> = session.forCurrentUser(
        whenLoggedOut = WorkoutsUiState(weekStart = mondayOf(LocalDate.now(clock)), today = LocalDate.now(clock)),
    ) { userId ->
        combine(
            weekStart,
            selectedDate,
            weekStart.flatMapLatest { workouts.observeSessionsBetween(userId, it, it.plusDays(6)) },
            workouts.observeWorkingSetHistory(userId),
            profiles?.observeLatestWeight(userId) ?: flowOf(null),
        ) { start, selected, sessions, history, weight ->
            buildWorkoutsUiState(start, LocalDate.now(clock), selected, sessions, history, weight?.weightKg)
        }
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
        val userId = session.currentUserId.value ?: return
        viewModelScope.launch {
            workouts.deleteSession(userId, sessionId)
            refreshTips(userId)
        }
    }

    fun updateSet(setId: Long, weightKg: Double, reps: Int) {
        val userId = session.currentUserId.value ?: return
        viewModelScope.launch {
            workouts.updateSet(userId, setId, weightKg, reps)
            refreshTips(userId)
        }
    }

    fun updateCardio(setId: Long, durationMin: Double, distanceKm: Double?) {
        val userId = session.currentUserId.value ?: return
        viewModelScope.launch { workouts.updateCardio(userId, setId, durationMin, distanceKm) }
    }

    /** Deleting the last set of a workout deletes the workout. */
    fun deleteSet(setId: Long) {
        val userId = session.currentUserId.value ?: return
        viewModelScope.launch {
            workouts.deleteSet(userId, setId)
            refreshTips(userId)
        }
    }

    /** After saving a workout, show the day it was saved to. */
    fun showDay(date: LocalDate) {
        weekStart.value = mondayOf(date)
        selectedDate.value = date
    }

    private fun changeWeek(weeks: Long) {
        weekStart.update { it.plusWeeks(weeks) }
        val today = LocalDate.now(clock)
        // Keep today selected when coming back to the current week; otherwise show the hint.
        selectedDate.value = if (mondayOf(today) == weekStart.value) today else null
    }

    /** Edited history can make an "add weight" tip appear or go away. */
    private suspend fun refreshTips(userId: Long) {
        runCatching { recommendations.refresh(userId) }
    }

    private fun mondayOf(date: LocalDate): LocalDate = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
}
