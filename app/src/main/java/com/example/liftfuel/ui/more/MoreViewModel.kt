package com.example.liftfuel.ui.more

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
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
    val isResetting: Boolean = false,
)

/** "More" tab: reminders, what's stored on the phone, and resetting the data. */
class MoreViewModel(
    private val appData: AppDataRepository,
) : ViewModel() {

    private val isResetting = MutableStateFlow(false)

    val uiState: StateFlow<MoreUiState> = combine(
        appData.observeReminders(),
        appData.observeCounts(),
        isResetting,
    ) { reminders, counts, resetting ->
        MoreUiState(reminders, counts, resetting)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MoreUiState())

    fun setReminderEnabled(id: Long, enabled: Boolean) {
        viewModelScope.launch { appData.setReminderEnabled(id, enabled) }
    }

    fun resetAllData() {
        if (isResetting.value) return
        viewModelScope.launch {
            isResetting.value = true
            try {
                appData.resetAllData()
            } finally {
                isResetting.value = false
            }
        }
    }
}
