package com.example.liftfuel.ui

import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.liftfuel.LiftFuelApp
import com.example.liftfuel.ui.more.MoreViewModel
import com.example.liftfuel.ui.profile.ProfileViewModel
import com.example.liftfuel.ui.stats.StatsViewModel
import com.example.liftfuel.ui.today.AddFoodViewModel
import com.example.liftfuel.ui.today.TodayViewModel
import com.example.liftfuel.ui.workouts.WorkoutsViewModel

/**
 * Creates every ViewModel with its repositories from [com.example.liftfuel.AppContainer].
 * Usage in a screen: `viewModel<TodayViewModel>(factory = AppViewModelProvider.Factory)`.
 */
object AppViewModelProvider {
    val Factory = viewModelFactory {
        initializer {
            val c = liftFuelApp().container
            TodayViewModel(c.diaryRepository, c.profileRepository, c.recommendationRepository, c.clock)
        }
        initializer {
            val c = liftFuelApp().container
            AddFoodViewModel(c.diaryRepository, c.clock)
        }
        initializer {
            val c = liftFuelApp().container
            WorkoutsViewModel(c.workoutRepository, c.clock)
        }
        initializer {
            val c = liftFuelApp().container
            StatsViewModel(c.diaryRepository, c.profileRepository, c.clock)
        }
        initializer {
            val c = liftFuelApp().container
            ProfileViewModel(c.profileRepository, c.clock)
        }
        initializer {
            MoreViewModel(liftFuelApp().container.appDataRepository)
        }
    }
}

private fun CreationExtras.liftFuelApp(): LiftFuelApp =
    this[AndroidViewModelFactory.APPLICATION_KEY] as LiftFuelApp
