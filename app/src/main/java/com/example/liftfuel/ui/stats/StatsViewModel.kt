package com.example.liftfuel.ui.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.liftfuel.data.auth.SessionRepository
import com.example.liftfuel.data.repository.DiaryRepository
import com.example.liftfuel.data.repository.ProfileRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import java.time.Clock
import java.time.LocalDate

/** Stats tab: calorie, macro, fibre and weight charts for 7, 14 or 31 days. */
class StatsViewModel(
    private val session: SessionRepository,
    private val diary: DiaryRepository,
    private val profiles: ProfileRepository,
    private val clock: Clock,
) : ViewModel() {

    private val period = MutableStateFlow(StatsPeriod.WEEK)

    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<StatsUiState> = session.forCurrentUser(whenLoggedOut = StatsUiState()) { userId ->
        period.flatMapLatest { period ->
            val today = LocalDate.now(clock)
            val from = today.minusDays(period.days - 1L)
            combine(
                diary.observeDailyTotals(userId, from, today),
                // 6 extra days so the first points of the weight trend have a full week behind them.
                profiles.observeWeightsBetween(userId, from.minusDays(6), today),
                profiles.observeProfile(userId),
            ) { daily, weights, profile ->
                buildStatsUiState(period, today, daily, weights, profile)
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StatsUiState())

    fun selectPeriod(newPeriod: StatsPeriod) {
        period.value = newPeriod
    }
}
