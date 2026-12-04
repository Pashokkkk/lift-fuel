package com.example.liftfuel.ui.photo

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.liftfuel.data.auth.SessionRepository
import com.example.liftfuel.data.local.entity.MealType
import com.example.liftfuel.data.repository.PhotoRepository
import com.example.liftfuel.ui.common.mealTypeFor
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate
import java.time.LocalTime

/**
 * Meal photo flow on the Today screen: pick or take a photo → AI analysis → check and fix
 * the foods → save them to the diary. Photos waiting for a connection are retried on start.
 */
class PhotoMealViewModel(
    private val session: SessionRepository,
    private val photos: PhotoRepository,
    private val clock: Clock,
) : ViewModel() {

    private val base = MutableStateFlow(newState(LocalDate.now(clock)))

    init {
        // Once per login: send photos that were taken without a connection.
        viewModelScope.launch {
            session.currentUserId.filterNotNull().distinctUntilChanged().collect { userId ->
                runCatching { photos.retryWaiting(userId) }
            }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<PhotoMealUiState> = session.forCurrentUser(whenLoggedOut = base.value) { userId ->
        base.map { it.analysisId }.distinctUntilChanged().flatMapLatest { id ->
            if (id == null) flowOf(null) else photos.observe(userId, id)
        }.combine(base) { photo, state -> buildPhotoMealUiState(state, photo) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), base.value)

    /** Photos on the Today screen that still need attention. */
    val waiting: StateFlow<List<WaitingPhotoUi>> = session.forCurrentUser(whenLoggedOut = emptyList()) { userId ->
        photos.observeUnsaved(userId).map { it.toWaitingUi() }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Opens the sheet on the camera / gallery choice for [date]. */
    fun startNew(date: LocalDate) {
        base.value = newState(date)
    }

    /** Opens a photo that is waiting, failed or ready to check. */
    fun open(waiting: WaitingPhotoUi) {
        base.value = newState(waiting.date).copy(analysisId = waiting.id, mealType = waiting.mealType)
    }

    fun onPhotoPicked(uri: String) {
        val userId = session.currentUserId.value ?: return
        val state = base.value
        base.update { it.copy(isImporting = true, importFailed = false) }
        viewModelScope.launch {
            val id = photos.importPhoto(userId, uri, state.date, state.mealType)
            base.update { it.copy(isImporting = false, importFailed = id == null, analysisId = id) }
            if (id != null) photos.analyze(userId, id)
        }
    }

    /** No camera app, or the picked file couldn't be opened. */
    fun onPickFailed() = base.update { it.copy(isImporting = false, importFailed = true) }

    fun retry() {
        val userId = session.currentUserId.value ?: return
        val id = base.value.analysisId ?: return
        viewModelScope.launch { photos.analyze(userId, id) }
    }

    fun setMealType(mealType: MealType) = base.update { it.copy(mealType = mealType) }

    fun updateItem(itemId: Long, name: String, grams: Double) {
        val userId = session.currentUserId.value ?: return
        viewModelScope.launch { photos.updateItem(userId, itemId, name, grams) }
    }

    fun deleteItem(itemId: Long) {
        val userId = session.currentUserId.value ?: return
        viewModelScope.launch { photos.deleteItem(userId, itemId) }
    }

    fun save(onSaved: (entries: Int) -> Unit) {
        val userId = session.currentUserId.value ?: return
        val state = uiState.value
        val id = state.analysisId ?: return
        if (!state.canSave) return
        viewModelScope.launch {
            base.update { it.copy(isSaving = true) }
            try {
                val count = photos.saveToDiary(userId, id, state.date, state.mealType)
                if (count > 0) onSaved(count)
            } finally {
                base.update { it.copy(isSaving = false) }
            }
        }
    }

    /** Deletes the photo and its result. */
    fun discard(onDone: () -> Unit) {
        val userId = session.currentUserId.value ?: return
        val id = base.value.analysisId
        viewModelScope.launch {
            if (id != null) photos.discard(userId, id)
            base.value = newState(base.value.date)
            onDone()
        }
    }

    private fun newState(date: LocalDate) = PhotoMealUiState(
        date = date,
        mealType = mealTypeFor(LocalTime.now(clock)),
        demoAnalyzer = photos.usesDemoAnalyzer,
    )
}
