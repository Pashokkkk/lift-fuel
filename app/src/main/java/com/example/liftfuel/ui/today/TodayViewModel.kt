package com.example.liftfuel.ui.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.liftfuel.data.auth.SessionRepository
import com.example.liftfuel.data.repository.DiaryRepository
import com.example.liftfuel.data.repository.ProfileRepository
import com.example.liftfuel.data.repository.RecommendationRepository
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
import java.time.LocalDate

/** Today tab: calories and macros for the chosen day, its meals and the active tips. */
class TodayViewModel(
    private val session: SessionRepository,
    private val diary: DiaryRepository,
    profiles: ProfileRepository,
    private val recommendations: RecommendationRepository,
    private val clock: Clock,
) : ViewModel() {

    private val selectedDate = MutableStateFlow(LocalDate.now(clock))

    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<TodayUiState> = session.forCurrentUser(
        whenLoggedOut = TodayUiState(date = LocalDate.now(clock), isToday = true),
    ) { userId ->
        combine(
            selectedDate,
            profiles.observeProfile(userId),
            selectedDate.flatMapLatest { diary.observeEntries(userId, it) },
            recommendations.observeActive(userId),
        ) { date, profile, entries, tips ->
            buildTodayUiState(date, LocalDate.now(clock), profile, entries, tips)
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = TodayUiState(date = selectedDate.value, isToday = true),
    )

    fun previousDay() = selectedDate.update { it.minusDays(1) }

    /** Can't go past today: there is nothing to log in the future. */
    fun nextDay() = selectedDate.update { if (it < LocalDate.now(clock)) it.plusDays(1) else it }

    fun goToToday() {
        selectedDate.value = LocalDate.now(clock)
    }

    fun deleteEntry(id: Long) {
        val userId = session.currentUserId.value ?: return
        viewModelScope.launch { diary.deleteEntry(userId, id) }
    }

    fun applyTip(id: Long) {
        val userId = session.currentUserId.value ?: return
        viewModelScope.launch { recommendations.apply(userId, id) }
    }

    fun dismissTip(id: Long) {
        val userId = session.currentUserId.value ?: return
        viewModelScope.launch { recommendations.dismiss(userId, id) }
    }
}
