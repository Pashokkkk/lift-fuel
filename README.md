# Lift & Fuel

Android app that combines gym workout tracking and food logging for people new to strength training.
Users set a goal (lose weight, gain muscle or maintain), log meals and workouts, and get simple
recommendations that always explain *why* they are shown. All data is stored locally (Room), so the app works offline.

## Status

- ✅ **Data layer**: Room database (15 tables, 12 DAOs), type converters, calorie/macro/fibre targets (Mifflin-St Jeor)
- ✅ **Mock data**: 153 foods, 48 exercises, 7 workout templates; debug builds also get a demo user with 5 weeks of history
- ✅ **UI (MVVM)**: five tabs — Today, Training, Stats, Profile, More — each with its own ViewModel and `StateFlow` UI state
  - Today: calorie ring, macro + fibre bars, meals by type, add food (search, portion, meal), tips that explain *why*
  - Training: week strip, workouts per day, total volume, personal records
  - Stats: 7 / 14 / 31 days — averages, calories vs target, macros, fibre, weight with 7-day average
  - Profile: daily targets (recalculate from latest weight), body parameters
  - More: reminders, data stored on the phone, reset all data
- ✅ **Unit tests**: 35 tests (seed data, converters, calculator, screen state builders, personal records)
- ✅ **Languages**: English (default) and Ukrainian
- ⏳ Onboarding, logging workouts, barcode scanning (Open Food Facts), meal photo analysis (Gemini), notifications

## Tech stack

Kotlin · Jetpack Compose + Material 3 · MVVM (ViewModel + StateFlow + repositories) · Room 2.8 + KSP · min SDK 26

## Project structure

```
app/src/main/java/com/example/liftfuel/
├── data/local/     Room entities, DAOs, query models, database, converters
├── data/seed/      built-in catalog + demo history generator
├── data/repository/ repositories — the only way ViewModels reach the database
├── domain/         business logic (NutritionCalculator, TrendCalculator)
└── ui/             one package per tab: XxxScreen (Compose) + XxxViewModel + XxxUiState
```

## Run

1. Open the project in Android Studio and let Gradle sync.
2. Run the `app` configuration on an emulator or phone (Android 8.0+).
3. Unit tests: right-click `app/src/test/java` → **Run Tests**.

Debug builds start with the demo user "Alex"; uninstall the app to reset the data.
