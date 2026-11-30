package com.example.liftfuel.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.liftfuel.data.local.entity.UserProfile
import com.example.liftfuel.data.local.entity.ageOn
import com.example.liftfuel.data.repository.ProfileRepository
import com.example.liftfuel.ui.common.DailyTargets
import com.example.liftfuel.ui.common.toDailyTargets
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate

data class ProfileUiState(
    val isLoading: Boolean = true,
    val profile: UserProfile? = null,
    val ageYears: Int? = null,
    val latestWeightKg: Double? = null,
    val targets: DailyTargets? = null,
    val isRecalculating: Boolean = false,
)

/** Profile tab: goals and body parameters. */
class ProfileViewModel(
    private val profiles: ProfileRepository,
    private val clock: Clock,
) : ViewModel() {

    private val isRecalculating = MutableStateFlow(false)

    val uiState: StateFlow<ProfileUiState> = combine(
        profiles.observeProfile(),
        profiles.observeLatestWeight(),
        isRecalculating,
    ) { profile, weight, recalculating ->
        ProfileUiState(
            isLoading = false,
            profile = profile,
            ageYears = profile?.ageOn(LocalDate.now(clock)),
            latestWeightKg = weight?.weightKg,
            targets = profile?.toDailyTargets(),
            isRecalculating = recalculating,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProfileUiState())

    fun recalculateTargets() {
        viewModelScope.launch {
            isRecalculating.value = true
            try {
                profiles.recalculateTargets()
            } finally {
                isRecalculating.value = false
            }
        }
    }
}
