package com.example.liftfuel.ui.onboarding

import com.example.liftfuel.data.local.entity.ActivityLevel
import com.example.liftfuel.data.local.entity.Goal
import com.example.liftfuel.data.local.entity.Sex
import com.example.liftfuel.domain.NutritionCalculator
import com.example.liftfuel.ui.AppState
import com.example.liftfuel.ui.appStateFor
import com.example.liftfuel.ui.common.parseWeightKg
import com.example.liftfuel.ui.common.sanitizeDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class OnboardingTest {

    private val valid = OnboardingForm(
        name = "Ira",
        sex = Sex.FEMALE,
        ageText = "24",
        heightText = "168",
        weightText = "64,5",
        activityLevel = ActivityLevel.LIGHT,
        goal = Goal.LOSE_WEIGHT,
        targetWeightText = "60",
    )

    @Test
    fun validFormBecomesInputWithCommaDecimals() {
        val input = valid.toInput()!!
        assertEquals(64.5, input.weightKg, 0.0)
        assertEquals(60.0, input.targetWeightKg!!, 0.0)
        assertEquals(24, input.ageYears)
    }

    @Test
    fun outOfRangeValuesAreRejected() {
        assertEquals(setOf(OnboardingField.AGE), valid.copy(ageText = "16").invalidFields())
        assertEquals(setOf(OnboardingField.HEIGHT), valid.copy(heightText = "90").invalidFields())
        assertEquals(setOf(OnboardingField.WEIGHT), valid.copy(weightText = "500").invalidFields())
        assertEquals(setOf(OnboardingField.NAME), valid.copy(name = " ").invalidFields())
    }

    @Test
    fun targetWeightMustMatchTheGoal() {
        assertEquals(setOf(OnboardingField.TARGET_WEIGHT), valid.copy(targetWeightText = "70").invalidFields())
        assertEquals(emptySet<OnboardingField>(), valid.copy(goal = Goal.GAIN_MUSCLE, targetWeightText = "70").invalidFields())
        // Optional, and ignored when maintaining.
        assertNull(valid.copy(targetWeightText = "").toInput()!!.targetWeightKg)
        assertNull(valid.copy(goal = Goal.MAINTAIN, targetWeightText = "40").toInput()!!.targetWeightKg)
    }

    @Test
    fun errorsForEmptyFieldsAppearOnlyAfterSubmit() {
        val empty = OnboardingForm(name = "Ira")
        assertEquals(emptySet<OnboardingField>(), buildOnboardingUiState(empty, submitAttempted = false, isSaving = false).errors)
        assertEquals(
            setOf(OnboardingField.AGE, OnboardingField.HEIGHT, OnboardingField.WEIGHT),
            buildOnboardingUiState(empty, submitAttempted = true, isSaving = false).errors,
        )
        // A wrong value that was typed in is shown straight away.
        assertEquals(setOf(OnboardingField.AGE), buildOnboardingUiState(empty.copy(ageText = "7"), false, false).errors)
    }

    @Test
    fun previewMatchesTheCalculatorOnceBodyDataIsValid() {
        assertNull(buildOnboardingUiState(valid.copy(heightText = ""), false, false).preview)
        val preview = buildOnboardingUiState(valid, false, false).preview
        assertNotNull(preview)
        assertEquals(NutritionCalculator.targets(Sex.FEMALE, 64.5, 168.0, 24, ActivityLevel.LIGHT, Goal.LOSE_WEIGHT), preview)
    }

    @Test
    fun appStateFollowsAccountAndProfile() {
        assertEquals(AppState.LoggedOut, appStateFor(1, displayName = null, hasProfile = false))
        assertEquals(AppState.NeedsProfile(1, "Ira"), appStateFor(1, "Ira", hasProfile = false))
        assertEquals(AppState.Ready(1), appStateFor(1, "Ira", hasProfile = true))
    }

    @Test
    fun weighInParsing() {
        assertEquals(72.5, parseWeightKg(" 72,5 ")!!, 0.0)
        assertNull(parseWeightKg("7"))
        assertNull(parseWeightKg("abc"))
        assertEquals("72.5", sanitizeDecimal("7a2..5"))
    }
}
