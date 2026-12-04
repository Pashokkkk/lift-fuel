package com.example.liftfuel

import android.content.Context
import android.util.Log
import com.example.liftfuel.data.auth.PasswordHasher
import com.example.liftfuel.data.auth.SessionRepository
import com.example.liftfuel.data.auth.SharedPreferencesSessionStore
import com.example.liftfuel.data.local.LiftFuelDatabase
import com.example.liftfuel.data.repository.AndroidTipTexts
import com.example.liftfuel.data.repository.AppDataRepository
import com.example.liftfuel.data.repository.DiaryRepository
import com.example.liftfuel.data.repository.ProfileRepository
import com.example.liftfuel.data.repository.RecommendationRepository
import com.example.liftfuel.data.repository.WorkoutRepository
import com.example.liftfuel.data.photo.AndroidPhotoStore
import com.example.liftfuel.data.remote.GeminiClient
import com.example.liftfuel.data.remote.GeminiFoodParser
import com.example.liftfuel.domain.food.FoodAiParser
import com.example.liftfuel.data.remote.GeminiMealPhotoAnalyzer
import com.example.liftfuel.data.remote.GeminiWorkoutParser
import com.example.liftfuel.domain.workout.WorkoutAiParser
import com.example.liftfuel.data.repository.PhotoRepository
import com.example.liftfuel.data.repository.ReminderRepository
import com.example.liftfuel.data.reminder.WorkManagerReminderScheduler
import com.example.liftfuel.domain.photo.FakeMealPhotoAnalyzer
import com.example.liftfuel.data.remote.OpenFoodFactsClient
import com.example.liftfuel.data.seed.DatabaseSeeder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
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

    private val passwordHasher = PasswordHasher()

    val seeder = DatabaseSeeder(database, passwordHasher, clock)

    /**
     * First-start seeding: the food/exercise catalog, plus the demo account in debug builds.
     * The app shows a loader until it completes, so the demo login always works.
     */
    val databaseReady: Deferred<Unit> = applicationScope.async {
        seeder.seedIfEmpty(includeDemoData = BuildConfig.SEED_DEMO_DATA)
    }

    val sessionRepository = SessionRepository(
        users = database.userDao(),
        reminders = database.reminderDao(),
        store = SharedPreferencesSessionStore(context),
        hasher = passwordHasher,
        clock = clock,
    )
    val profileRepository = ProfileRepository(database, clock)
    val diaryRepository = DiaryRepository(
        db = database,
        products = OpenFoodFactsClient(
            userAgent = "LiftFuel/${BuildConfig.VERSION_NAME} (Android; https://github.com/Pashokkkk/lift-fuel)",
        ),
        preferUkrainian = { context.getString(R.string.content_language) == "uk" },
        clock = clock,
    )
    val workoutRepository = WorkoutRepository(database, clock)
    /**
     * Meal photos go to Gemini when GEMINI_API_KEY is set in local.properties; without a key the
     * offline demo analyzer answers, so the flow still works (and is labelled "demo").
     */
    val photoRepository = PhotoRepository(
        db = database,
        analyzer = if (BuildConfig.GEMINI_API_KEY.isNotBlank()) {
            GeminiMealPhotoAnalyzer(apiKey = BuildConfig.GEMINI_API_KEY, model = BuildConfig.GEMINI_MODEL)
        } else {
            FakeMealPhotoAnalyzer()
        },
        store = AndroidPhotoStore(context),
        language = { context.getString(R.string.content_language) },
        log = { message, error -> Log.w("LiftFuel", message, error) },
        clock = clock,
    )
    /**
     * Workout notes in any style go to Gemini first when GEMINI_API_KEY is set (fast Flash-Lite model);
     * without a key, or when the AI can't answer, the offline parser recognises them.
     */
    val workoutAi: WorkoutAiParser? = if (BuildConfig.GEMINI_API_KEY.isNotBlank()) {
        GeminiWorkoutParser(
            GeminiClient(
                apiKey = BuildConfig.GEMINI_API_KEY,
                model = GeminiWorkoutParser.MODELS.first(),
                fallbackModels = GeminiWorkoutParser.MODELS.drop(1),
                readTimeoutMs = GeminiWorkoutParser.READ_TIMEOUT_MS,
            ),
        )
    } else {
        null
    }
    /** Meal notes with any wording go to Gemini too (same fast model); estimated dishes are marked as estimates. */
    val foodAi: FoodAiParser? = if (BuildConfig.GEMINI_API_KEY.isNotBlank()) {
        GeminiFoodParser(
            client = GeminiClient(
                apiKey = BuildConfig.GEMINI_API_KEY,
                model = GeminiWorkoutParser.MODELS.first(),
                fallbackModels = GeminiWorkoutParser.MODELS.drop(1),
                readTimeoutMs = GeminiFoodParser.READ_TIMEOUT_MS,
            ),
            language = { context.getString(R.string.content_language) },
        )
    } else {
        null
    }
    val recommendationRepository = RecommendationRepository(database, profileRepository, AndroidTipTexts(context), clock)
    val appDataRepository = AppDataRepository(database)
    val reminderRepository = ReminderRepository(
        db = database,
        scheduler = WorkManagerReminderScheduler(context),
        currentUserId = { sessionRepository.currentUserId.value },
        clock = clock,
    )
}
