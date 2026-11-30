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
