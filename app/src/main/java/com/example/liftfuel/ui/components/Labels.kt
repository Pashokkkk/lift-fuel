package com.example.liftfuel.ui.components

import androidx.annotation.PluralsRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.example.liftfuel.R
import com.example.liftfuel.data.local.entity.ActivityLevel
import com.example.liftfuel.data.local.entity.Goal
import com.example.liftfuel.data.local.entity.MealType
import com.example.liftfuel.data.local.entity.Sex
import com.example.liftfuel.domain.food.FoodNames
import com.example.liftfuel.domain.workout.ExerciseNames
import com.example.liftfuel.domain.workout.ParsedSet
import com.example.liftfuel.domain.workout.WorkoutKind
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

// Text helpers shared by the screens. Everything user-visible comes from strings.xml
// (English by default, Ukrainian in values-uk), dates follow the phone's language.

@Composable
fun mealTypeLabel(type: MealType): String = stringResource(
    when (type) {
        MealType.BREAKFAST -> R.string.meal_breakfast
        MealType.LUNCH -> R.string.meal_lunch
        MealType.DINNER -> R.string.meal_dinner
        MealType.SNACK -> R.string.meal_snack
    },
)

@Composable
fun sexLabel(sex: Sex): String = stringResource(if (sex == Sex.MALE) R.string.sex_male else R.string.sex_female)

@Composable
fun activityLabel(level: ActivityLevel): String = stringResource(
    when (level) {
        ActivityLevel.SEDENTARY -> R.string.activity_sedentary
        ActivityLevel.LIGHT -> R.string.activity_light
        ActivityLevel.MODERATE -> R.string.activity_moderate
        ActivityLevel.ACTIVE -> R.string.activity_active
        ActivityLevel.VERY_ACTIVE -> R.string.activity_very_active
    },
)

@Composable
fun goalLabel(goal: Goal): String = stringResource(
    when (goal) {
        Goal.LOSE_WEIGHT -> R.string.goal_lose
        Goal.GAIN_MUSCLE -> R.string.goal_gain
        Goal.MAINTAIN -> R.string.goal_maintain
    },
)

/** Plurals through the classic Resources API ("1 тренування", "5 тренувань"). */
@Composable
fun quantityString(@PluralsRes id: Int, count: Int): String =
    LocalContext.current.resources.getQuantityString(id, count, count)

fun formatInt(value: Double): String = value.roundToInt().toString()

/** 52.5 → "52.5" (or "52,5" in Ukrainian), 50.0 → "50". */
fun formatKg(value: Double): String =
    if (value % 1.0 == 0.0) value.toInt().toString() else String.format(Locale.getDefault(), "%.1f", value)

fun formatSignedKg(value: Double): String {
    val text = String.format(Locale.getDefault(), "%.1f", kotlin.math.abs(value))
    return when {
        value > 0.05 -> "+$text"
        value < -0.05 -> "−$text"
        else -> text
    }
}

private fun locale(): Locale = Locale.getDefault()

/** "30 листопада" / "30 November". */
fun LocalDate.dayMonth(): String = format(DateTimeFormatter.ofPattern("d MMMM", locale()))

/** "понеділок" / "Monday". */
fun LocalDate.weekdayName(): String = dayOfWeek.getDisplayName(TextStyle.FULL, locale())

/** "пн" / "Mon". */
fun LocalDate.weekdayShort(): String = dayOfWeek.getDisplayName(TextStyle.SHORT, locale())

/** "пн" / "Mon" for a day of the week. */
fun weekdayShortOf(day: java.time.DayOfWeek): String = day.getDisplayName(TextStyle.SHORT, locale())

/** "Понеділок, 30 листопада". */
fun LocalDate.weekdayDayMonth(): String = weekdayName().replaceFirstChar { it.titlecase(locale()) } + ", " + dayMonth()

/** "30 ЛИСТ. – 6 ГРУД." for the week header. */
fun weekRange(start: LocalDate, end: LocalDate): String {
    val formatter = DateTimeFormatter.ofPattern("d MMM", locale())
    return "${start.format(formatter)} – ${end.format(formatter)}"
}

/** Built-in foods are stored with English names; show the Ukrainian one when the app is in Ukrainian. */
@Composable
fun foodLabel(name: String): String =
    if (stringResource(R.string.content_language) == "uk") FoodNames.ukrainian(name) ?: name else name

/** Built-in exercises are stored with English names; show the Ukrainian one when the app is in Ukrainian. */
@Composable
fun exerciseLabel(name: String): String =
    if (stringResource(R.string.content_language) == "uk") ExerciseNames.ukrainian(name) ?: name else name

@Composable
fun workoutKindLabel(kind: WorkoutKind): String = stringResource(
    when (kind) {
        WorkoutKind.PUSH -> R.string.workout_kind_push
        WorkoutKind.PULL -> R.string.workout_kind_pull
        WorkoutKind.LEGS -> R.string.workout_kind_legs
        WorkoutKind.UPPER -> R.string.workout_kind_upper
        WorkoutKind.FULL_BODY -> R.string.workout_kind_full_body
        WorkoutKind.CARDIO -> R.string.workout_kind_cardio
    },
)

/** 52.5 → "52.5", 2.25 → "2.25", 40.0 → "40" (decimal comma in Ukrainian); at most [decimals] decimals. */
fun formatNumber(value: Double, decimals: Int = 2): String {
    val text = String.format(Locale.getDefault(), "%.${decimals}f", value)
    val separator = java.text.DecimalFormatSymbols.getInstance(Locale.getDefault()).decimalSeparator
    return if (separator in text) text.trimEnd('0').trimEnd(separator) else text
}

/** "40 min · 6.5 km", "40 min", or "? min · 5 km" when the time is missing. */
@Composable
fun cardioLabel(durationMin: Double?, distanceKm: Double?): String {
    val time = durationMin?.let { stringResource(R.string.cardio_minutes, formatNumber(it, 1)) } ?: stringResource(R.string.cardio_no_minutes)
    val distance = distanceKm?.let { stringResource(R.string.cardio_km, formatNumber(it)) }
    return if (distance != null) "$time · $distance" else time
}

/** "80 kg × 5", "Bodyweight × 10" or "? kg × 5" when a weighted set has no weight yet. */
@Composable
fun setLabel(weightKg: Double, reps: Int, bodyweight: Boolean): String = when {
    weightKg > 0.0 -> stringResource(R.string.workouts_set, formatKg(weightKg), reps)
    bodyweight -> stringResource(R.string.workouts_set_bodyweight, reps)
    else -> stringResource(R.string.workouts_set_no_weight, reps)
}

/** "75 kg × 5, 5, 4" when the weight is the same, otherwise "75 kg × 5, 80 kg × 3". */
@Composable
fun setsSummary(sets: List<ParsedSet>, bodyweight: Boolean): String {
    if (sets.isEmpty()) return ""
    if (sets[0].isCardio) return cardioLabel(sets[0].durationMin, sets[0].distanceKm)
    val sameWeight = sets.all { it.weightKg == sets[0].weightKg }
    return if (sameWeight) {
        setLabel(sets[0].weightKg, sets[0].reps, bodyweight) + sets.drop(1).joinToString("") { ", ${it.reps}" }
    } else {
        sets.map { setLabel(it.weightKg, it.reps, bodyweight) }.joinToString(", ")
    }
}
