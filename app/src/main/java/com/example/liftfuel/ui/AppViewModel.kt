package com.example.liftfuel.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.liftfuel.data.auth.SessionRepository
import com.example.liftfuel.data.repository.ProfileRepository
import com.example.liftfuel.data.repository.RecommendationRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Which part of the app to show. */
sealed interface AppState {
    /** First start: the database is still being filled. */
    data object Loading : AppState

    data object LoggedOut : AppState

    /** Registered, but the body data and goal haven't been entered yet. */
    data class NeedsProfile(val userId: Long, val displayName: String) : AppState

    data class Ready(val userId: Long) : AppState
}

/** Root ViewModel: login screen → onboarding → the five tabs. */
class AppViewModel(
    private val session: SessionRepository,
    private val profiles: ProfileRepository,
    private val recommendations: RecommendationRepository,
    private val awaitDatabase: suspend () -> Unit,
) : ViewModel() {

    /** The user whose tips were already checked in this app run. */
    private var tipsCheckedFor: Long? = null

    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<AppState> = flow {
        awaitDatabase()
        session.dropSessionIfUserMissing()
        emitAll(
            session.currentUserId.flatMapLatest { userId ->
                if (userId == null) {
                    flowOf(AppState.LoggedOut)
                } else {
                    combine(session.observeUser(userId), profiles.observeProfile(userId)) { user, profile ->
                        appStateFor(userId, user?.displayName, hasProfile = profile != null)
                    }
                }
            },
        )
    }.onEach { state ->
        // Opening the app (or logging in) runs the tip rules once on the latest data.
        if (state is AppState.Ready && tipsCheckedFor != state.userId) {
            tipsCheckedFor = state.userId
            viewModelScope.launch { runCatching { recommendations.refresh(state.userId) } }
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, AppState.Loading)
}

/** Pure decision, unit-tested: a missing user (deleted account) means logged out. */
fun appStateFor(userId: Long, displayName: String?, hasProfile: Boolean): AppState = when {
    displayName == null -> AppState.LoggedOut
    !hasProfile -> AppState.NeedsProfile(userId, displayName)
    else -> AppState.Ready(userId)
}
