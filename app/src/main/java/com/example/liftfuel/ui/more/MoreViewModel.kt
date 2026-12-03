package com.example.liftfuel.ui.more

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.liftfuel.data.auth.SessionRepository
import com.example.liftfuel.data.local.entity.Reminder
import com.example.liftfuel.data.local.model.TableCounts
import com.example.liftfuel.data.repository.AppDataRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class MoreUiState(
    val reminders: List<Reminder> = emptyList(),
    val counts: TableCounts? = null,
    val isDeleting: Boolean = false,
)

/** "More" tab: reminders, what this user has stored, and deleting the account. */
class MoreViewModel(
    private val session: SessionRepository,
    private val appData: AppDataRepository,
) : ViewModel() {

    private val isDeleting = MutableStateFlow(false)

    val uiState: StateFlow<MoreUiState> = session.forCurrentUser(whenLoggedOut = MoreUiState()) { userId ->
        combine(
            appData.observeReminders(userId),
            appData.observeCounts(userId),
            isDeleting,
        ) { reminders, counts, deleting ->
            MoreUiState(reminders, counts, deleting)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MoreUiState())

    fun setReminderEnabled(id: Long, enabled: Boolean) {
        val userId = session.currentUserId.value ?: return
        viewModelScope.launch { appData.setReminderEnabled(userId, id, enabled) }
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
