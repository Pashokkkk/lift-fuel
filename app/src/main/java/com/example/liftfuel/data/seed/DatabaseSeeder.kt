package com.example.liftfuel.data.seed

import androidx.room.withTransaction
import com.example.liftfuel.data.auth.PasswordHasher
import com.example.liftfuel.data.local.LiftFuelDatabase
import com.example.liftfuel.data.local.entity.TemplateExercise
import com.example.liftfuel.data.local.entity.User
import com.example.liftfuel.data.local.entity.WorkoutTemplate
import java.time.Clock
import java.time.LocalDate

/**
 * Fills an empty database:
 * - the shared catalog (foods, exercises, templates) on every install;
 * - the demo account "alex" / "demo1234" with five weeks of history (tips are then found by
 *   RecommendationEngine on the first start), only when
 *   [seedIfEmpty] is called with includeDemoData = true (debug builds, see BuildConfig.SEED_DEMO_DATA).
 */
class DatabaseSeeder(
    private val db: LiftFuelDatabase,
    private val hasher: PasswordHasher,
    private val clock: Clock = Clock.systemDefaultZone(),
) {

    suspend fun seedIfEmpty(includeDemoData: Boolean) {
        db.withTransaction {
            if (db.foodDao().count() == 0) {
                seedCatalog()
            } else {
                addNewBuiltInFoods()
                addNewBuiltInExercises()
            }
            if (includeDemoData && db.userDao().findByLogin(DEMO_LOGIN) == null) seedDemoAccount()
        }
    }

    /** Built-in foods added in an app update reach phones that were seeded by an older version. */
    private suspend fun addNewBuiltInFoods() {
        val existing = db.foodDao().getAll().map { it.name }.toSet()
        val missing = FoodSeed.foods(createdAt = clock.instant()).filter { it.name !in existing }
        if (missing.isNotEmpty()) db.foodDao().insertAll(missing)
    }

    /** The same for exercises (cardio came in database version 4). */
    private suspend fun addNewBuiltInExercises() {
        val existing = db.exerciseDao().getAll().map { it.name.lowercase() }.toSet()
        val missing = ExerciseSeed.exercises().filter { it.name.lowercase() !in existing }
        if (missing.isNotEmpty()) db.exerciseDao().insertAll(missing)
    }

    private suspend fun seedCatalog() {
        val now = clock.instant()
        db.foodDao().insertAll(FoodSeed.foods(createdAt = now))
        db.exerciseDao().insertAll(ExerciseSeed.exercises())

        val exerciseIds = db.exerciseDao().getAll().associate { it.name to it.id }
        TemplateSeed.templates.forEachIndexed { index, template ->
            db.workoutTemplateDao().insertWithExercises(
                template = WorkoutTemplate(
                    name = template.name,
                    description = template.description,
                    sortOrder = index,
                    isBuiltIn = true,
                    createdAt = now,
                ),
                items = template.items.map { item ->
                    TemplateExercise(
                        templateId = 0,
                        exerciseId = exerciseIds[item.exerciseName]
                            ?: error("Template \"${template.name}\" uses unknown exercise \"${item.exerciseName}\""),
                        position = 0,
                        targetSets = item.sets,
                        repRangeMin = item.repMin,
                        repRangeMax = item.repMax,
                        restSeconds = item.restSeconds,
                    )
                },
            )
        }
    }

    private suspend fun seedDemoAccount() {
        val now = clock.instant()
        val password = hasher.hash(DEMO_PASSWORD)
        val userId = db.userDao().insert(
            User(
                login = DEMO_LOGIN,
                displayName = "Alex",
                passwordHash = password.hash,
                passwordSalt = password.salt,
                createdAt = now,
            ),
        )
        // The demo user has all reminders switched on.
        db.reminderDao().insertAll(ReminderSeed.defaults(userId).map { it.copy(enabled = true) })

        val catalog = CatalogLookup(
            foods = db.foodDao().getAll(),
            exercises = db.exerciseDao().getAll(),
            templates = db.workoutTemplateDao().getAll(),
        )
        val history = DemoDataGenerator(
            today = LocalDate.now(clock),
            zone = clock.zone,
            catalog = catalog,
            userId = userId,
        ).generate()

        db.userProfileDao().upsert(history.profile)
        db.weightDao().insertAll(history.weights)
        db.mealEntryDao().insertAll(history.meals)

        history.photoMeals.forEach { photo ->
            val analysisId = db.photoAnalysisDao().insertWithItems(photo.analysis, photo.items)
            db.mealEntryDao().insertAll(photo.entries.map { it.copy(photoAnalysisId = analysisId) })
        }

        history.favorites.forEach { favorite ->
            db.favoriteMealDao().insertWithItems(favorite.meal, favorite.items)
        }
        history.workouts.forEach { workout ->
            db.workoutDao().insertSessionWithSets(workout.session, workout.sets)
        }
        // Tips are not seeded: RecommendationEngine finds them in this history on the first start.
    }

    companion object {
        const val DEMO_LOGIN = "alex"
        const val DEMO_PASSWORD = "demo1234"
    }
}
