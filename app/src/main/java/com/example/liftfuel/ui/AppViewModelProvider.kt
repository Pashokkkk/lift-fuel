package com.example.liftfuel.ui

import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.liftfuel.BuildConfig
import com.example.liftfuel.LiftFuelApp
import com.example.liftfuel.ui.auth.AuthViewModel
import com.example.liftfuel.ui.more.MoreViewModel
import com.example.liftfuel.ui.onboarding.OnboardingViewModel
import com.example.liftfuel.ui.photo.PhotoMealViewModel
import com.example.liftfuel.ui.profile.ProfileViewModel
import com.example.liftfuel.ui.stats.StatsViewModel
import com.example.liftfuel.ui.today.AddFoodViewModel
import com.example.liftfuel.ui.today.LogFoodViewModel
import com.example.liftfuel.ui.today.TodayViewModel
import com.example.liftfuel.ui.workouts.LogWorkoutViewModel
import com.example.liftfuel.ui.workouts.WorkoutsViewModel

/**
 * Creates every ViewModel with its repositories from [com.example.liftfuel.AppContainer].
 * Usage in a screen: `viewModel<TodayViewModel>(factory = AppViewModelProvider.Factory)`.
 */
object AppViewModelProvider {
    val Factory = viewModelFactory {
        initializer {
            val c = liftFuelApp().container
            AppViewModel(
                c.sessionRepository,
                c.profileRepository,
                c.recommendationRepository,
                awaitDatabase = { runCatching { c.databaseReady.await() } },
            )
        }
        initializer {
            AuthViewModel(liftFuelApp().container.sessionRepository, showDemoHint = BuildConfig.SEED_DEMO_DATA)
        }
        initializer {
            val c = liftFuelApp().container
            OnboardingViewModel(c.profileRepository, c.clock)
        }
        initializer {
            val c = liftFuelApp().container
            TodayViewModel(c.sessionRepository, c.diaryRepository, c.profileRepository, c.recommendationRepository, c.clock)
        }
        initializer {
            val c = liftFuelApp().container
            AddFoodViewModel(c.sessionRepository, c.diaryRepository, c.clock)
        }
        initializer {
            val c = liftFuelApp().container
            PhotoMealViewModel(c.sessionRepository, c.photoRepository, c.clock)
        }
        initializer {
            val c = liftFuelApp().container
            LogFoodViewModel(c.sessionRepository, c.diaryRepository, c.clock, c.foodAi)
        }
        initializer {
            val c = liftFuelApp().container
            WorkoutsViewModel(c.sessionRepository, c.workoutRepository, c.recommendationRepository, c.clock, c.profileRepository)
        }
        initializer {
            val c = liftFuelApp().container
            LogWorkoutViewModel(c.sessionRepository, c.workoutRepository, c.recommendationRepository, c.clock, c.workoutAi)
        }
        initializer {
            val c = liftFuelApp().container
            StatsViewModel(c.sessionRepository, c.diaryRepository, c.profileRepository, c.clock, c.workoutRepository)
        }
        initializer {
            val c = liftFuelApp().container
            ProfileViewModel(c.sessionRepository, c.profileRepository, c.recommendationRepository, c.clock)
        }
        initializer {
            val c = liftFuelApp().container
            MoreViewModel(c.sessionRepository, c.appDataRepository, c.reminderRepository)
        }
    }
}

private fun CreationExtras.liftFuelApp(): LiftFuelApp =
    this[AndroidViewModelFactory.APPLICATION_KEY] as LiftFuelApp
