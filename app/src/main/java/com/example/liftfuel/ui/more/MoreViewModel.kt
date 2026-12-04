package com.example.liftfuel.ui.more

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.liftfuel.data.auth.SessionRepository
import com.example.liftfuel.data.local.entity.Reminder
import com.example.liftfuel.data.local.model.TableCounts
import com.example.liftfuel.data.repository.AppDataRepository
import com.example.liftfuel.data.repository.ReminderRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalTime

data class MoreUiState(
    val reminders: List<Reminder> = emptyList(),
    val counts: TableCounts? = null,
    val isDeleting: Boolean = false,
) {
    /** At least one reminder is on: worth warning if notifications are blocked. */
    val anyReminderEnabled: Boolean get() = reminders.any { it.enabled }
}

/** "More" tab: reminders, what this user has stored, and deleting the account. */
class MoreViewModel(
    private val session: SessionRepository,
    private val appData: AppDataRepository,
    private val reminders: ReminderRepository,
) : ViewModel() {

    private val isDeleting = MutableStateFlow(false)

    val uiState: StateFlow<MoreUiState> = session.forCurrentUser(whenLoggedOut = MoreUiState()) { userId ->
        combine(
            reminders.observe(userId),
            appData.observeCounts(userId),
            isDeleting,
        ) { reminderList, counts, deleting ->
            MoreUiState(reminderList, counts, deleting)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MoreUiState())

    fun setReminderEnabled(id: Long, enabled: Boolean) {
        val userId = session.currentUserId.value ?: return
        viewModelScope.launch { reminders.setEnabled(userId, id, enabled) }
    }

    /** New time and days from the edit dialog (at least one day; the dialog doesn't allow none). */
    fun updateReminder(id: Long, time: LocalTime, days: Set<DayOfWeek>) {
        val userId = session.currentUserId.value ?: return
        viewModelScope.launch { reminders.update(userId, id, time, days) }
    }

    /** Shows the reminder right away, so the user can see what it looks like. */
    fun sendTest(id: Long) {
        val userId = session.currentUserId.value ?: return
        viewModelScope.launch { reminders.sendTest(userId, id) }
    }

    /** Deletes the account and all of its data; the app then shows the login screen. */
    fun deleteAccount() {
        if (isDeleting.value) return
        viewModelScope.launch {
            isDeleting.value = true
            try {
                session.deleteCurrentAccount()
            } finally {
                isDeleting.value = false
            }
        }
    }
}
