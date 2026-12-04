package com.example.liftfuel.ui.onboarding

import com.example.liftfuel.data.local.entity.ActivityLevel
import com.example.liftfuel.data.local.entity.Goal
import com.example.liftfuel.data.local.entity.Sex
import com.example.liftfuel.domain.NutritionCalculator
import com.example.liftfuel.ui.common.BodyLimits
import com.example.liftfuel.ui.common.parseDecimal

enum class OnboardingField { NAME, AGE, HEIGHT, WEIGHT, TARGET_WEIGHT }

/** What the user has typed so far (text fields stay text until saved). */
data class OnboardingForm(
    val name: String = "",
    val sex: Sex = Sex.MALE,
    val ageText: String = "",
    val heightText: String = "",
    val weightText: String = "",
    val activityLevel: ActivityLevel = ActivityLevel.MODERATE,
    val goal: Goal = Goal.MAINTAIN,
    /** Optional; only asked for when the goal is to lose or gain. */
    val targetWeightText: String = "",
)

/** A fully valid form, ready to be saved. */
data class OnboardingInput(
    val name: String,
    val sex: Sex,
    val ageYears: Int,
    val heightCm: Double,
    val weightKg: Double,
    val activityLevel: ActivityLevel,
    val goal: Goal,
    val targetWeightKg: Double?,
)

data class OnboardingUiState(
    val form: OnboardingForm = OnboardingForm(),
    /** Fields to mark red: typed-in values that are wrong, or every problem after "Start" was pressed. */
    val errors: Set<OnboardingField> = emptySet(),
    /** Targets calculated live as soon as age, height and weight are valid. */
    val preview: NutritionCalculator.Targets? = null,
    val isSaving: Boolean = false,
) {
    val showsTargetWeight: Boolean get() = form.goal != Goal.MAINTAIN
}

private fun OnboardingForm.age(): Int? = ageText.trim().toIntOrNull()?.takeIf { it in BodyLimits.AGE_YEARS }

private fun OnboardingForm.height(): Double? = parseDecimal(heightText)?.takeIf { it in BodyLimits.HEIGHT_CM }

private fun OnboardingForm.weight(): Double? = parseDecimal(weightText)?.takeIf { it in BodyLimits.WEIGHT_KG }

/** Target weight must be realistic and point the right way: below for losing, above for gaining. */
private fun OnboardingForm.targetWeight(): Double? {
    val target = parseDecimal(targetWeightText)?.takeIf { it in BodyLimits.WEIGHT_KG } ?: return null
    val current = weight() ?: return target
    return when (goal) {
        Goal.LOSE_WEIGHT -> target.takeIf { it < current }
        Goal.GAIN_MUSCLE -> target.takeIf { it > current }
        Goal.MAINTAIN -> null
    }
}

/** Every field with a problem (an empty optional target weight is fine). */
fun OnboardingForm.invalidFields(): Set<OnboardingField> = buildSet {
    if (name.isBlank()) add(OnboardingField.NAME)
    if (age() == null) add(OnboardingField.AGE)
    if (height() == null) add(OnboardingField.HEIGHT)
    if (weight() == null) add(OnboardingField.WEIGHT)
    if (goal != Goal.MAINTAIN && targetWeightText.isNotBlank() && targetWeight() == null) {
        add(OnboardingField.TARGET_WEIGHT)
    }
}

fun OnboardingForm.toInput(): OnboardingInput? {
    if (invalidFields().isNotEmpty()) return null
    return OnboardingInput(
        name = name.trim(),
        sex = sex,
        ageYears = age() ?: return null,
        heightCm = height() ?: return null,
        weightKg = weight() ?: return null,
        activityLevel = activityLevel,
        goal = goal,
        targetWeightKg = if (goal == Goal.MAINTAIN) null else targetWeight(),
    )
}

fun buildOnboardingUiState(form: OnboardingForm, submitAttempted: Boolean, isSaving: Boolean): OnboardingUiState {
    val invalid = form.invalidFields()
    val errors = if (submitAttempted) {
        invalid
    } else {
        // Before "Start", only complain about fields the user has already typed into.
        invalid.filterTo(mutableSetOf()) { field ->
            when (field) {
                OnboardingField.NAME -> false
                OnboardingField.AGE -> form.ageText.isNotBlank()
                OnboardingField.HEIGHT -> form.heightText.isNotBlank()
                OnboardingField.WEIGHT -> form.weightText.isNotBlank()
                OnboardingField.TARGET_WEIGHT -> true
            }
        }
    }
    val age = form.age()
    val height = form.height()
    val weight = form.weight()
    val preview = if (age != null && height != null && weight != null) {
        NutritionCalculator.targets(form.sex, weight, height, age, form.activityLevel, form.goal)
    } else {
        null
    }
    return OnboardingUiState(form = form, errors = errors, preview = preview, isSaving = isSaving)
}
