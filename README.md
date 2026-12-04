# Lift & Fuel

Android app that combines gym workout tracking and food logging for people new to strength training.
Users set a goal (lose weight, gain muscle or maintain), log meals and workouts, and get simple
recommendations that always explain *why* they are shown. All data is stored locally (Room), so the app works offline.

## Status

- ✅ **Accounts**: local registration and login (no internet needed). Passwords are stored as salted PBKDF2 hashes;
  every user sees only their own meals, workouts, weigh-ins, tips and reminders
- ✅ **Onboarding**: after sign-up — sex, age, height, weight, activity, goal → daily targets calculated live
- ✅ **Data layer**: Room database (16 tables, 13 DAOs), every user table linked to `users` with `ON DELETE CASCADE`,
  type converters, calorie/macro/fibre targets (Mifflin-St Jeor); schema v4 adds cardio columns with a real
  migration (3 → 4), so logged data is kept
- ✅ **Mock data**: 159 foods, 48 strength exercises + 8 kinds of cardio, 7 workout templates; debug builds also get a demo account with 5 weeks of history
- ✅ **UI (MVVM)**: five tabs — Today, Training, Stats, Profile, More — each with its own ViewModel and `StateFlow` UI state
  - Today: calorie ring, macro + fibre bars, meals by type, add food (search, portion, meal), tips that explain *why*;
    **barcode**: scan with the camera (Google code scanner, no camera permission) or type the digits → local foods first,
    then Open Food Facts (cached in the foods table, so a product scanned once works offline);
    **meal photo**: take a photo or pick one from the gallery → Gemini suggests the foods with portions, calories and
    confidence → fix names or grams (macros follow the portion), choose the meal, save to the diary as estimates.
    Without internet the photo waits on the Today screen and is analysed later; without an API key a demo analyzer is used
  - Training: week strip, workouts per day, total volume, personal records;
    **log a workout by text or voice** — "Squat 80 for 5, 5, 4", "Жим лежачи 60 кг 3x8", "Підтягування 3 по 10" —
    recognised into cards you can check (last time, new record), fix and save; tap any saved set to edit or delete it.
    With a Gemini key the note goes to the AI first (Flash-Lite, any writing style, answers must use the app's exercise
    names); offline, without a key or after 12 s the built-in parser recognises it, e.g.
    "pull ups with weight 3 sets by 15, 20, 25 kg 10, 8, 6 reps".
    **Cardio** (running, walking, stationary bike, elliptical, rowing machine, stair climber, jump rope, swimming) is
    logged as time and an optional distance: "40 minutes running", "біг 5 км за 30 хв", "run 3 miles 30 min",
    "гребля 2000 м 9:30"; it shows as one row "40 min · 5 km" that you tap to edit
  - Stats: 7 / 14 / 31 days — averages, calories vs target, macros, fibre, weight with 7-day average, and workouts:
    count, sets, tonnes lifted, cardio minutes and km, and **estimated calories burned** (2024 Compendium of Physical
    Activities: 3.5 MET, 5 MET for heavy sets, × body weight × time; ≈ 2.5 min per set for workouts logged afterwards;
    cardio uses each activity's own MET, running and walking by speed when the distance is given). Each workout card
    and the week summary show the estimate too; it is information only, because the daily target already includes
    the activity level
  - Profile: daily targets (recalculate from latest weight), body parameters, log today's weight, log out
  - More: reminders (on/off, time and days, "Send a test now"), what is stored for you, delete account
- ✅ **Tips engine** (`domain/recommendation/RecommendationEngine`): three rules on the user's own data, each tip says *why*:
  - calories: 7-day average weight now vs two weeks ago against the goal's pace → ±100–150 kcal (never below 1500/1200);
  - add weight: every working set of the latest workout hit its reps → next weight (bodyweight: one more rep);
  - protein: under 90 % of the target over the last week → a reminder, withdrawn when protein is back on track.
  Runs when the app opens and after a workout, a set edit or a weigh-in; texts are in the app's language
- ✅ **Reminders** (WorkManager + notifications): log a meal (breakfast / lunch / dinner by time), workout day,
  daily summary (calories and protein against the goals). They skip what is already logged, are dropped when
  more than 3 hours late, only show for the logged-in account, and open the right tab when tapped.
  Android 13+ asks for the notification permission when a reminder is switched on
- ✅ **Food by voice or text** (`domain/food/FoodPhraseParser`, offline): "200 г курячої грудки, рис і банан на обід"
  → chicken 200 g, rice 1 serving, banana 1 serving, meal = lunch → check, change portions → add all to the diary.
  Understands grams/kg/ml/l, pieces, halves, cups, spoons, servings, number words, "з/with" combinations
  ("кава з молоком" → latte) and foods said one after another. With a Gemini key, dictated meals (or "Recognise with AI")
  also go to the AI: any wording, foods matched to the food table by exact name, and dishes the table doesn't have
  ("котлета по-київськи") estimated and saved as estimates; the offline result is used when the AI can't answer
- ✅ **Ukrainian food names**: all 159 built-in foods (incl. гречка, борщ, вареники, сирники, кефір, сметана) are shown
  and found in Ukrainian ("кур" → chicken breast); stored names stay English, so data is the same in both languages
- ✅ **Unit tests**: 140 tests (seed data, converters, calculator, screen state builders, personal records,
  password hashing, login/registration, onboarding validation, workout phrase parsing, tip rules,
  Open Food Facts parsing, Gemini request/response and model fallback, photo review state, reminder rules,
  dictated meals and Ukrainian food search, AI workout recognition against a local fake Gemini server,
  calories burned and workout stats, cardio parsing and MET by speed)
- ✅ **Languages**: English (default) and Ukrainian

## Tech stack

Kotlin · Jetpack Compose + Material 3 · MVVM (ViewModel + StateFlow + repositories) · Room 2.8 + KSP ·
Google code scanner · Open Food Facts API · Gemini API (meal photos) · WorkManager (reminders) · min SDK 26

## Project structure

```
app/src/main/java/com/example/liftfuel/
├── data/auth/      accounts: PasswordHasher, SessionStore, SessionRepository (register / login / logout)
├── data/local/     Room entities, DAOs, query models, database, converters
├── data/remote/    Open Food Facts client + parser (barcode), Gemini meal photo analyzer
├── data/reminder/  WorkManager scheduler, ReminderWorker, notifications
├── data/photo/     photo storage: copies, downsizes (max 1024 px) and rotates photos into app storage
├── data/seed/      built-in catalog + demo history generator
├── data/repository/ repositories — the only way ViewModels reach the database
├── domain/         business logic (NutritionCalculator, TrendCalculator,
│                   workout/: WorkoutTextParser, ExerciseMatcher, Ukrainian exercise names,
│                            WorkoutCalories + CardioActivities (MET values);
│                   recommendation/: RecommendationEngine, TipTexts;
│                   photo/: MealPhotoAnalyzer interface + offline demo analyzer;
│                   reminder/: ReminderPlanner — when a reminder is due and what it says;
│                   food/: FoodNames (Ukrainian names), FoodMatcher + FoodPhraseParser (dictated meals))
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
and written to Logcat (tag `LiftFuel`). The same key turns on AI recognition of workout notes and dictated meals; only the note's text and the exercise or
food list are sent.
The photo is downsized to 1024 px before it is sent. The free tier is fine for testing; a public release would call
Gemini through a backend (or Firebase AI Logic + App Check) so the key is not shipped inside the APK.
