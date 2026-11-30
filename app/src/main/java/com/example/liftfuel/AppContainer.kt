package com.example.liftfuel

import android.content.Context
import com.example.liftfuel.data.local.LiftFuelDatabase
import com.example.liftfuel.data.repository.AppDataRepository
import com.example.liftfuel.data.repository.DiaryRepository
import com.example.liftfuel.data.repository.ProfileRepository
import com.example.liftfuel.data.repository.RecommendationRepository
import com.example.liftfuel.data.repository.WorkoutRepository
import com.example.liftfuel.data.seed.DatabaseSeeder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.time.Clock

/**
 * Manual dependency injection: one instance per app, created in [LiftFuelApp].
 * ViewModels get their repositories from here through AppViewModelProvider.
 */
class AppContainer(context: Context) {

    /** Lives as long as the process; for work that must not be cancelled with a screen. */
    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val clock: Clock = Clock.systemDefaultZone()

    val database: LiftFuelDatabase = LiftFuelDatabase.build(context)

    val seeder = DatabaseSeeder(database, clock)

    val profileRepository = ProfileRepository(database, clock)
    val diaryRepository = DiaryRepository(database, clock)
    val workoutRepository = WorkoutRepository(database)
    val recommendationRepository = RecommendationRepository(database, profileRepository, clock)
    val appDataRepository = AppDataRepository(database, seeder, seedDemoData = BuildConfig.SEED_DEMO_DATA)
}
