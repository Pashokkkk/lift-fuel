package com.example.liftfuel.ui.profile

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.liftfuel.data.auth.SessionRepository
import com.example.liftfuel.data.local.entity.UserProfile
import com.example.liftfuel.data.local.entity.ageOn
import com.example.liftfuel.data.repository.ProfileRepository
import com.example.liftfuel.data.repository.RecommendationRepository
import com.example.liftfuel.ui.common.DailyTargets
import com.example.liftfuel.ui.common.parseWeightKg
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
    /** The account's login, shown as "@alex". */
    val login: String? = null,
    val profile: UserProfile? = null,
    val ageYears: Int? = null,
    val latestWeightKg: Double? = null,
    val latestWeightDate: LocalDate? = null,
    val targets: DailyTargets? = null,
    val isRecalculating: Boolean = false,
)

/** Profile tab: goals, body parameters, weigh-ins and logging out. */
class ProfileViewModel(
    private val session: SessionRepository,
    private val profiles: ProfileRepository,
    private val recommendations: RecommendationRepository,
    private val clock: Clock,
) : ViewModel() {

    private val isRecalculating = MutableStateFlow(false)

    val uiState: StateFlow<ProfileUiState> = session.forCurrentUser(whenLoggedOut = ProfileUiState()) { userId ->
        combine(
            session.observeUser(userId),
            profiles.observeProfile(userId),
            profiles.observeLatestWeight(userId),
            isRecalculating,
        ) { user, profile, weight, recalculating ->
            ProfileUiState(
                isLoading = false,
                login = user?.login,
                profile = profile,
                ageYears = profile?.ageOn(LocalDate.now(clock)),
                latestWeightKg = weight?.weightKg,
                latestWeightDate = weight?.date,
                targets = profile?.toDailyTargets(),
                isRecalculating = recalculating,
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ProfileUiState())

    fun recalculateTargets() {
        val userId = session.currentUserId.value ?: return
        viewModelScope.launch {
            isRecalculating.value = true
            try {
                profiles.recalculateTargets(userId)
            } finally {
                isRecalculating.value = false
            }
        }
    }

    /** Saves today's weigh-in; returns false (and saves nothing) when the text isn't a valid weight. */
    fun logWeight(text: String): Boolean {
        val weightKg = parseWeightKg(text) ?: return false
        val userId = session.currentUserId.value ?: return false
        viewModelScope.launch {
            profiles.logWeight(userId, weightKg)
            // The weight trend drives the calorie tip.
            runCatching { recommendations.refresh(userId) }
        }
        return true
    }

    fun logout() = session.logout()
}
