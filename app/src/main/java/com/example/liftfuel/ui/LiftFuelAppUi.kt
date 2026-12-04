package com.example.liftfuel.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.liftfuel.R
import com.example.liftfuel.ui.auth.AuthRoute
import com.example.liftfuel.ui.more.MoreRoute
import com.example.liftfuel.ui.onboarding.OnboardingRoute
import com.example.liftfuel.ui.profile.ProfileRoute
import com.example.liftfuel.ui.stats.StatsRoute
import com.example.liftfuel.ui.today.TodayRoute
import com.example.liftfuel.ui.workouts.WorkoutsRoute
import com.example.liftfuel.ui.theme.Amber
import com.example.liftfuel.ui.theme.Background
import com.example.liftfuel.ui.theme.Outline
import com.example.liftfuel.ui.theme.TextSecondary
import kotlinx.coroutines.launch

/** The five bottom-bar tabs from the design. */
enum class AppTab(@StringRes val label: Int, @DrawableRes val icon: Int) {
    TODAY(R.string.tab_today, R.drawable.ic_home),
    WORKOUTS(R.string.tab_workouts, R.drawable.ic_dumbbell),
    STATS(R.string.tab_stats, R.drawable.ic_stats),
    PROFILE(R.string.tab_profile, R.drawable.ic_person),
    MORE(R.string.tab_more, R.drawable.ic_settings),
}

/** Root: loader → login/registration → onboarding → the five tabs, decided by [AppViewModel]. */
@Composable
fun LiftFuelAppUi(
    openTab: AppTab? = null,
    onTabOpened: () -> Unit = {},
    viewModel: AppViewModel = viewModel(factory = AppViewModelProvider.Factory),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    when (val current = state) {
        AppState.Loading -> LoadingScreen()
        AppState.LoggedOut -> AuthRoute()
        is AppState.NeedsProfile -> OnboardingRoute(userId = current.userId, displayName = current.displayName)
        is AppState.Ready -> MainTabs(openTab, onTabOpened)
    }
}

@Composable
private fun LoadingScreen() {
    Box(Modifier.fillMaxSize().background(Background), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = Amber)
    }
}

/**
 * App shell: bottom navigation + one screen per tab. Each screen gets its own ViewModel
 * (scoped to the activity, so a tab keeps its state when you switch away and back).
 * Logging out removes this from the screen, so the next user starts on Today.
 */
@Composable
private fun MainTabs(openTab: AppTab?, onTabOpened: () -> Unit) {
    var tab by rememberSaveable { mutableStateOf(AppTab.TODAY) }
    // A tapped reminder notification opens its tab (Today for meals, Workouts for workout days).
    LaunchedEffect(openTab) {
        if (openTab != null) {
            tab = openTab
            onTabOpened()
        }
    }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val showMessage: (String) -> Unit = { message ->
        scope.launch {
            snackbar.currentSnackbarData?.dismiss()
            snackbar.showSnackbar(message)
        }
    }

    Scaffold(
        containerColor = Background,
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = { BottomBar(selected = tab, onSelect = { tab = it }) },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when (tab) {
                AppTab.TODAY -> TodayRoute(showMessage)
                AppTab.WORKOUTS -> WorkoutsRoute(showMessage)
                AppTab.STATS -> StatsRoute()
                AppTab.PROFILE -> ProfileRoute(showMessage)
                AppTab.MORE -> MoreRoute(showMessage)
            }
        }
    }
}

@Composable
private fun BottomBar(selected: AppTab, onSelect: (AppTab) -> Unit) {
    Column {
        HorizontalDivider(color = Outline)
        NavigationBar(containerColor = Background, tonalElevation = 0.dp) {
            AppTab.entries.forEach { tab ->
                NavigationBarItem(
                    selected = tab == selected,
                    onClick = { onSelect(tab) },
                    icon = { Icon(painterResource(tab.icon), contentDescription = null) },
                    label = { Text(stringResource(tab.label), maxLines = 1) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = Amber,
                        selectedTextColor = Amber,
                        indicatorColor = Color.Transparent,
                        unselectedIconColor = TextSecondary,
                        unselectedTextColor = TextSecondary,
                    ),
                )
            }
        }
    }
}
