package com.example.liftfuel.ui.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.liftfuel.data.local.entity.ActivityLevel
import com.example.liftfuel.data.local.entity.Goal
import com.example.liftfuel.data.local.entity.Sex
import com.example.liftfuel.data.repository.ProfileRepository
import com.example.liftfuel.ui.common.sanitizeDecimal
import com.example.liftfuel.ui.common.sanitizeInt
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate

/**
 * First screen after registration: body data and goal → calorie and macro targets.
 * Saving creates the profile and the first weigh-in; the root ViewModel then opens the tabs.
 */
class OnboardingViewModel(
    private val profiles: ProfileRepository,
    private val clock: Clock,
) : ViewModel() {

    private var userId: Long? = null
    private val form = MutableStateFlow(OnboardingForm())
    private val submitAttempted = MutableStateFlow(false)
    private val isSaving = MutableStateFlow(false)

    val uiState: StateFlow<OnboardingUiState> = combine(form, submitAttempted, isSaving) { form, attempted, saving ->
        buildOnboardingUiState(form, attempted, saving)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), OnboardingUiState())

    /** Called when the screen opens; a different user gets a fresh form with their name filled in. */
    fun start(userId: Long, displayName: String) {
        if (this.userId == userId) return
        this.userId = userId
        form.value = OnboardingForm(name = displayName)
        submitAttempted.value = false
    }

    fun onNameChange(text: String) = form.update { it.copy(name = text.take(40)) }
    fun onSexChange(sex: Sex) = form.update { it.copy(sex = sex) }
    fun onAgeChange(text: String) = form.update { it.copy(ageText = sanitizeInt(text, maxLength = 2)) }
    fun onHeightChange(text: String) = form.update { it.copy(heightText = sanitizeDecimal(text)) }
    fun onWeightChange(text: String) = form.update { it.copy(weightText = sanitizeDecimal(text)) }
    fun onActivityChange(level: ActivityLevel) = form.update { it.copy(activityLevel = level) }
    fun onGoalChange(goal: Goal) = form.update { it.copy(goal = goal) }
    fun onTargetWeightChange(text: String) = form.update { it.copy(targetWeightText = sanitizeDecimal(text)) }

    fun save() {
        val userId = userId ?: return
        if (isSaving.value) return
        submitAttempted.value = true
        val input = form.value.toInput() ?: return
        viewModelScope.launch {
            isSaving.value = true
            try {
                profiles.createProfile(
                    userId = userId,
                    name = input.name,
                    sex = input.sex,
                    birthDate = LocalDate.now(clock).minusYears(input.ageYears.toLong()),
                    heightCm = input.heightCm,
                    weightKg = input.weightKg,
                    activityLevel = input.activityLevel,
                    goal = input.goal,
                    targetWeightKg = input.targetWeightKg,
                )
            } finally {
                isSaving.value = false
            }
        }
    }
}
