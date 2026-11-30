package com.example.liftfuel.domain

import com.example.liftfuel.data.local.entity.WeightEntry
import java.time.LocalDate

/** Smooths daily weigh-ins so water-weight noise doesn't hide the real trend. */
object TrendCalculator {

    /**
     * For each of [days], the average of the weigh-ins in the [window] days ending on that day,
     * or null if there were none. Pass entries from before the first day too, so the first
     * points already have a full window.
     */
    fun movingAverage(entries: List<WeightEntry>, days: List<LocalDate>, window: Int = 7): List<Double?> =
        days.map { day ->
            val from = day.minusDays(window - 1L)
            entries.filter { it.date in from..day }
                .map { it.weightKg }
                .takeIf { it.isNotEmpty() }
                ?.average()
        }
}
