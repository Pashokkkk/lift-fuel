# Lift & Fuel

Android app that combines gym workout tracking and food logging for people new to strength training.
Users set a goal (lose weight, gain muscle or maintain), log meals and workouts, and get simple
recommendations that always explain *why* they are shown. All data is stored locally (Room), so the app works offline.

## Status

- ✅ **Accounts**: local registration and login (no internet needed). Passwords are stored as salted PBKDF2 hashes;
  every user sees only their own meals, workouts, weigh-ins, tips and reminders
- ✅ **Onboarding**: after sign-up — sex, age, height, weight, activity, goal → daily targets calculated live
- ✅ **Data layer**: Room database (16 tables, 13 DAOs), every user table linked to `users` with `ON DELETE CASCADE`,
  type converters, calorie/macro/fibre targets (Mifflin-St Jeor)
- ✅ **Mock data**: 153 foods, 48 exercises, 7 workout templates; debug builds also get a demo account with 5 weeks of history
- ✅ **UI (MVVM)**: five tabs — Today, Training, Stats, Profile, More — each with its own ViewModel and `StateFlow` UI state
  - Today: calorie ring, macro + fibre bars, meals by type, add food (search, portion, meal), tips that explain *why*;
    **barcode**: scan with the camera (Google code scanner, no camera permission) or type the digits → local foods first,
    then Open Food Facts (cached in the foods table, so a product scanned once works offline);
    **meal photo**: take a photo or pick one from the gallery → Gemini suggests the foods with portions, calories and
    confidence → fix names or grams (macros follow the portion), choose the meal, save to the diary as estimates.
    Without internet the photo waits on the Today screen and is analysed later; without an API key a demo analyzer is used
  - Training: week strip, workouts per day, total volume, personal records;
    **log a workout by text or voice** — "Squat 80 for 5, 5, 4", "Жим лежачи 60 кг 3x8", "Підтягування 3 по 10" —
    recognised offline into cards you can check (last time, new record), fix and save; tap any saved set to edit or delete it
  - Stats: 7 / 14 / 31 days — averages, calories vs target, macros, fibre, weight with 7-day average
  - Profile: daily targets (recalculate from latest weight), body parameters, log today's weight, log out
  - More: reminders, what is stored for you, delete account
- ✅ **Tips engine** (`domain/recommendation/RecommendationEngine`): three rules on the user's own data, each tip says *why*:
  - calories: 7-day average weight now vs two weeks ago against the goal's pace → ±100–150 kcal (never below 1500/1200);
  - add weight: every working set of the latest workout hit its reps → next weight (bodyweight: one more rep);
  - protein: under 90 % of the target over the last week → a reminder, withdrawn when protein is back on track.
  Runs when the app opens and after a workout, a set edit or a weigh-in; texts are in the app's language
- ✅ **Unit tests**: 86 tests (seed data, converters, calculator, screen state builders, personal records,
  password hashing, login/registration, onboarding validation, workout phrase parsing, tip rules,
  Open Food Facts parsing, Gemini request/response, photo review state)
- ✅ **Languages**: English (default) and Ukrainian
- ⏳ Reminder notifications, voice food logging

## Tech stack

Kotlin · Jetpack Compose + Material 3 · MVVM (ViewModel + StateFlow + repositories) · Room 2.8 + KSP ·
Google code scanner · Open Food Facts API · Gemini API (meal photos) · min SDK 26

## Project structure

```
app/src/main/java/com/example/liftfuel/
├── data/auth/      accounts: PasswordHasher, SessionStore, SessionRepository (register / login / logout)
├── data/local/     Room entities, DAOs, query models, database, converters
├── data/remote/    Open Food Facts client + parser (barcode), Gemini meal photo analyzer
├── data/photo/     photo storage: copies, downsizes (max 1024 px) and rotates photos into app storage
├── data/seed/      built-in catalog + demo history generator
├── data/repository/ repositories — the only way ViewModels reach the database
├── domain/         business logic (NutritionCalculator, TrendCalculator,
│                   workout/: WorkoutTextParser, ExerciseMatcher, Ukrainian exercise names;
│                   recommendation/: RecommendationEngine, TipTexts;
│                   photo/: MealPhotoAnalyzer interface + offline demo analyzer)
└── ui/             AppViewModel (login → onboarding → tabs), auth/, onboarding/,
                    and one package per tab: XxxScreen (Compose) + XxxViewModel + XxxUiState
```

## Run

1. Open the project in Android Studio and let Gradle sync.
2. Run the `app` configuration on an emulator or phone (Android 8.0+).
3. Unit tests: right-click `app/src/test/java` → **Run Tests**.

Debug builds include a demo account with five weeks of history: login **alex**, password **demo1234**
(the login screen has a hint that fills it in). Create your own account with **Sign up** — it starts empty.
Deleting the demo account in More → Delete account removes its data; it is created again on the next app start.

Barcode test codes: `3017620422003` (Nutella) or `5449000000996` (Coca-Cola) need internet;
built-in foods such as Greek yogurt `2001234000017` work offline. Product data © Open Food Facts contributors, ODbL.

### Meal photos with Gemini

Without a key the app uses a **demo analyzer** (a sample plate, clearly marked in the app) so the whole flow works offline.
For real recognition:

1. Create a free API key in [Google AI Studio](https://aistudio.google.com/apikey).
2. Add it to `local.properties` in the project root (this file is in `.gitignore` — never commit the key):
   ```
   GEMINI_API_KEY=your-key
   # optional, default: gemini-3.5-flash
   GEMINI_MODEL=gemini-3.5-flash
   ```
3. Sync Gradle and run the app again.

Gemini is asked to think briefly (`thinkingLevel: low`), so a plate usually takes a few seconds.
If the main model is overloaded (HTTP 503), out of free quota (429), not found or silent for 40 s, the app tries
`gemini-3.1-flash-lite` and then `gemini-flash-latest`; the reason is shown under "Details" in the photo sheet
and written to Logcat (tag `LiftFuel`). The photo is downsized to 1024 px before it is sent. The free tier is fine for testing; a public release would call
Gemini through a backend (or Firebase AI Logic + App Check) so the key is not shipped inside the APK.
