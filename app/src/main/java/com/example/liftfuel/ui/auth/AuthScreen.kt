package com.example.liftfuel.ui.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.liftfuel.R
import com.example.liftfuel.data.auth.AuthError
import com.example.liftfuel.data.auth.SessionRepository
import com.example.liftfuel.ui.AppViewModelProvider
import com.example.liftfuel.ui.components.AmberButton
import com.example.liftfuel.ui.components.LfCard
import com.example.liftfuel.ui.components.LfTextField
import com.example.liftfuel.ui.components.SegmentedTabs
import com.example.liftfuel.ui.components.TipBanner
import com.example.liftfuel.ui.theme.Amber
import com.example.liftfuel.ui.theme.Background
import com.example.liftfuel.ui.theme.Danger
import com.example.liftfuel.ui.theme.OnAmber
import com.example.liftfuel.ui.theme.TextPrimary
import com.example.liftfuel.ui.theme.TextSecondary

@Composable
fun AuthRoute(viewModel: AuthViewModel = viewModel(factory = AppViewModelProvider.Factory)) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    AuthScreen(
        state = state,
        onModeChange = viewModel::setMode,
        onLoginChange = viewModel::onLoginChange,
        onNameChange = viewModel::onNameChange,
        onPasswordChange = viewModel::onPasswordChange,
        onSubmit = viewModel::submit,
        onFillDemo = viewModel::fillDemoAccount,
    )
}

/** Login and registration on one screen, switched by the tabs at the top. */
@Composable
fun AuthScreen(
    state: AuthUiState,
    onModeChange: (AuthMode) -> Unit,
    onLoginChange: (String) -> Unit,
    onNameChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onFillDemo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showPassword by rememberSaveable { mutableStateOf(false) }
    val isRegister = state.mode == AuthMode.REGISTER

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Background)
            .systemBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Spacer(Modifier.height(24.dp))
        Box(
            Modifier.size(72.dp).clip(CircleShape).background(Amber).align(Alignment.CenterHorizontally),
            contentAlignment = Alignment.Center,
        ) {
            Icon(painterResource(R.drawable.ic_dumbbell), contentDescription = null, tint = OnAmber, modifier = Modifier.size(38.dp))
        }
        Text(
            stringResource(R.string.app_name),
            style = MaterialTheme.typography.headlineLarge,
            color = TextPrimary,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            stringResource(R.string.auth_tagline),
            style = MaterialTheme.typography.bodyLarge,
            color = TextSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))

        SegmentedTabs(
            options = listOf(stringResource(R.string.auth_tab_login), stringResource(R.string.auth_tab_register)),
            selectedIndex = state.mode.ordinal,
            onSelect = { onModeChange(AuthMode.entries[it]) },
        )

        LfCard(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            LfTextField(
                value = state.login,
                onValueChange = onLoginChange,
                label = stringResource(R.string.auth_login),
                keyboardType = KeyboardType.Ascii,
            )
            if (isRegister) {
                LfTextField(
                    value = state.displayName,
                    onValueChange = onNameChange,
                    label = stringResource(R.string.auth_name),
                    capitalization = KeyboardCapitalization.Words,
                )
            }
            LfTextField(
                value = state.password,
                onValueChange = onPasswordChange,
                label = stringResource(R.string.auth_password),
                keyboardType = KeyboardType.Password,
                imeAction = ImeAction.Done,
                onDone = onSubmit,
                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { showPassword = !showPassword }) {
                        Icon(
                            painterResource(if (showPassword) R.drawable.ic_visibility_off else R.drawable.ic_visibility),
                            contentDescription = stringResource(
                                if (showPassword) R.string.cd_hide_password else R.string.cd_show_password,
                            ),
                        )
                    }
                },
            )
            if (isRegister) {
                Text(
                    stringResource(
                        R.string.auth_rules,
                        SessionRepository.MIN_LOGIN_LENGTH,
                        SessionRepository.MIN_PASSWORD_LENGTH,
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
            }
        }

        val error = state.error
        if (error != null) {
            Text(authErrorText(error), style = MaterialTheme.typography.bodyMedium, color = Danger)
        }

        AmberButton(
            text = stringResource(
                when {
                    state.isSubmitting -> R.string.auth_wait
                    isRegister -> R.string.auth_register_button
                    else -> R.string.auth_login_button
                },
            ),
            onClick = onSubmit,
            enabled = state.canSubmit,
            modifier = Modifier.fillMaxWidth(),
        )

        if (state.showDemoHint && !isRegister) {
            TipBanner(text = stringResource(R.string.auth_demo_hint), onClick = onFillDemo)
        }

        Text(
            stringResource(R.string.auth_local_note),
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun authErrorText(error: AuthError): String = when (error) {
    AuthError.LOGIN_TOO_SHORT -> stringResource(R.string.auth_error_login_short, SessionRepository.MIN_LOGIN_LENGTH)
    AuthError.NAME_EMPTY -> stringResource(R.string.auth_error_name)
    AuthError.PASSWORD_TOO_SHORT -> stringResource(R.string.auth_error_password_short, SessionRepository.MIN_PASSWORD_LENGTH)
    AuthError.LOGIN_TAKEN -> stringResource(R.string.auth_error_taken)
    AuthError.WRONG_CREDENTIALS -> stringResource(R.string.auth_error_wrong)
}
