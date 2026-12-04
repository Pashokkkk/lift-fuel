package com.example.liftfuel.data.reminder

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.liftfuel.R
import com.example.liftfuel.data.local.entity.MealType
import com.example.liftfuel.domain.reminder.ReminderNotice
import java.text.NumberFormat

/** Turns a [ReminderNotice] into a notification in the app language; tapping it opens the right tab. */
class ReminderNotifier(private val context: Context) {

    @SuppressLint("MissingPermission") // checked in canNotify()
    fun show(reminderId: Long, notice: ReminderNotice) {
        if (!canNotify()) return
        createChannel()
        val (title, text) = texts(notice)
        val tab = if (notice is ReminderNotice.WorkoutDay) TAB_WORKOUTS else TAB_TODAY
        // The app's own launch intent (MainActivity); an already open app gets it in onNewIntent.
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            ?.putExtra(EXTRA_OPEN_TAB, tab)
        val open = launch?.let {
            PendingIntent.getActivity(
                context,
                reminderId.toInt(),
                it,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(ContextCompat.getColor(context, R.color.notification_accent))
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_BASE + reminderId.toInt(), notification)
        } catch (e: SecurityException) {
            // Permission was taken away in the meantime; nothing to show.
        }
    }

    private fun canNotify(): Boolean {
        val permitted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        return permitted && NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    private fun createChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.notif_channel_reminders),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply { description = context.getString(R.string.notif_channel_reminders_desc) }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private fun texts(notice: ReminderNotice): Pair<String, String> {
        val number = NumberFormat.getIntegerInstance(context.resources.configuration.locales[0])
        return when (notice) {
            is ReminderNotice.LogMeal -> context.getString(
                when (notice.mealType) {
                    MealType.BREAKFAST -> R.string.notif_meal_title_breakfast
                    MealType.LUNCH -> R.string.notif_meal_title_lunch
                    MealType.DINNER, MealType.SNACK -> R.string.notif_meal_title_dinner
                },
            ) to context.getString(R.string.notif_meal_text)
            is ReminderNotice.WorkoutDay -> context.getString(R.string.notif_workout_title) to
                if (notice.lastWorkoutName != null) {
                    context.getString(R.string.notif_workout_text_last, notice.lastWorkoutName)
                } else {
                    context.getString(R.string.notif_workout_text)
                }
            is ReminderNotice.DailySummary ->
                if (notice.hasTargets) {
                    context.getString(R.string.notif_summary_title, number.format(notice.kcal), number.format(notice.kcalTarget)) to
                        context.getString(
                            if (notice.proteinLow) R.string.notif_summary_protein_low else R.string.notif_summary_protein_ok,
                            number.format(notice.proteinG),
                            number.format(notice.proteinTargetG),
                        )
                } else {
                    context.getString(R.string.notif_summary_title_plain, number.format(notice.kcal)) to
                        context.getString(R.string.notif_summary_text_plain, number.format(notice.proteinG))
                }
            ReminderNotice.NothingLogged ->
                context.getString(R.string.notif_summary_empty_title) to context.getString(R.string.notif_summary_empty_text)
        }
    }

    companion object {
        const val CHANNEL_ID = "reminders"
        private const val NOTIFICATION_ID_BASE = 1_000

        /** Read by MainActivity: which tab to show; values are AppTab names. */
        const val EXTRA_OPEN_TAB = "com.example.liftfuel.OPEN_TAB"
        const val TAB_TODAY = "TODAY"
        const val TAB_WORKOUTS = "WORKOUTS"
    }
}
