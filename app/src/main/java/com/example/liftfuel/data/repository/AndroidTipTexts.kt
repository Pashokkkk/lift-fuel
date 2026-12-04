package com.example.liftfuel.data.repository

import android.content.Context
import androidx.annotation.StringRes
import com.example.liftfuel.R
import com.example.liftfuel.domain.recommendation.CalorieReason
import com.example.liftfuel.domain.recommendation.TipDraft
import com.example.liftfuel.domain.recommendation.TipText
import com.example.liftfuel.domain.recommendation.TipTexts
import com.example.liftfuel.domain.workout.ExerciseNames
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

/** Tip texts from strings.xml, in the language the app is running in. */
class AndroidTipTexts(context: Context) : TipTexts {

    private val context = context.applicationContext

    private fun s(@StringRes id: Int, vararg args: Any): String = context.getString(id, *args)

    private val locale: Locale get() = Locale.getDefault()

    private fun kg(value: Double): String =
        if (value % 1.0 == 0.0) value.toInt().toString() else String.format(locale, "%.1f", value)

    private fun signedKg(value: Double): String = String.format(locale, "%+.2f", value)

    private fun day(date: LocalDate): String =
        date.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", locale)).replaceFirstChar { it.titlecase(locale) }

    private fun exerciseName(name: String): String =
        if (s(R.string.content_language) == "uk") ExerciseNames.ukrainian(name) ?: name else name

    override fun calorie(tip: TipDraft.Calorie): TipText {
        val message = when (tip.reason) {
            CalorieReason.LOSE_STALLED -> R.string.tip_calorie_lose_stalled
            CalorieReason.LOSE_TOO_FAST -> R.string.tip_calorie_lose_fast
            CalorieReason.GAIN_STALLED -> R.string.tip_calorie_gain_stalled
            CalorieReason.GAIN_TOO_FAST -> R.string.tip_calorie_gain_fast
            CalorieReason.MAINTAIN_DRIFT -> R.string.tip_calorie_maintain
        }
        val expectation = when (tip.reason) {
            CalorieReason.LOSE_STALLED, CalorieReason.LOSE_TOO_FAST -> R.string.tip_expect_lose
            CalorieReason.GAIN_STALLED, CalorieReason.GAIN_TOO_FAST -> R.string.tip_expect_gain
            CalorieReason.MAINTAIN_DRIFT -> R.string.tip_expect_maintain
        }
        return TipText(
            title = s(if (tip.deltaKcal < 0) R.string.tip_calorie_down_title else R.string.tip_calorie_up_title, abs(tip.deltaKcal)),
            message = s(message, tip.newTargetKcal, tip.currentTargetKcal),
            reason = s(R.string.tip_calorie_reason, kg(round1(tip.earlierAvgKg)), kg(round1(tip.recentAvgKg)), signedKg(tip.weeklyChangeKg)) +
                " " + s(expectation),
        )
    }

    override fun increaseWeight(tip: TipDraft.IncreaseWeight): TipText {
        val name = exerciseName(tip.exercise.name)
        val first = tip.sets.first()
        val firstLabel = if (first.weightKg > 0.0) {
            s(R.string.workouts_set, kg(first.weightKg), first.reps)
        } else {
            s(R.string.workouts_set_bodyweight, first.reps)
        }
        val summary = firstLabel + tip.sets.drop(1).joinToString("") { ", ${it.reps}" }
        val reason = s(
            if (tip.planned) R.string.tip_weight_reason_planned else R.string.tip_weight_reason_same,
            day(tip.sessionDate),
            summary,
        )
        return if (tip.isBodyweight) {
            TipText(
                title = s(R.string.tip_reps_title, name),
                message = s(R.string.tip_reps_message, tip.nextReps),
                reason = reason,
            )
        } else {
            TipText(
                title = s(R.string.tip_weight_title, name, kg(tip.exercise.weightIncrementKg)),
                message = s(R.string.tip_weight_message, kg(tip.nextWeightKg)),
                reason = reason,
            )
        }
    }

    override fun protein(tip: TipDraft.Protein): TipText = TipText(
        title = s(R.string.tip_protein_title),
        message = s(R.string.tip_protein_message, tip.targetG),
        reason = s(R.string.tip_protein_reason, tip.averageG, tip.percent),
    )

    private fun round1(value: Double): Double = Math.round(value * 10) / 10.0
}
