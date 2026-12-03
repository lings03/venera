@file:Suppress("ktlint:standard:max-line-length")

package com.lings.venera.ui.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.lings.venera.AppContainer
import com.lings.venera.core.AppLogger
import com.lings.venera.generated.resources.Res
import com.lings.venera.generated.resources.android_windows_and_macos_use_system_authentication_when_available_pin_remains_a_4ac42fd0
import com.lings.venera.generated.resources.application_lock
import com.lings.venera.generated.resources.application_lock_disabled
import com.lings.venera.generated.resources.application_lock_enabled
import com.lings.venera.generated.resources.confirm_pin
import com.lings.venera.generated.resources.disable_application_lock
import com.lings.venera.generated.resources.disable_application_lock_and_remove_pin
import com.lings.venera.generated.resources.disable_application_lock_and_remove_the_saved_pin
import com.lings.venera.generated.resources.failed_to_set_pin
import com.lings.venera.generated.resources.set_a_pin_with_at_least_four_digits_before_enabling_the_lock
import com.lings.venera.generated.resources.set_pin
import com.lings.venera.generated.resources.system_authentication_is_preferred_and_pin_is_always_available_as_a_fallback
import com.lings.venera.generated.resources.system_authentication_is_unavailable_on_this_platform
import com.lings.venera.generated.resources.system_authentication_succeeded
import com.lings.venera.generated.resources.system_authentication_was_cancelled_or_failed
import com.lings.venera.generated.resources.test_system_authentication
import com.lings.venera.generated.resources.test_venera_application_lock
import com.lings.venera.i18n.localizedString
import com.lings.venera.platform.AuthenticationResult
import com.lings.venera.ui.components.AppConfirmDialog
import com.lings.venera.ui.components.AppFeedbackEffect
import com.lings.venera.ui.components.PageScaffold
import com.lings.venera.ui.components.SettingsInputCard
import com.lings.venera.ui.vector
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.BasicComponentDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Ok
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import com.lings.venera.ui.components.VeneraIconButton as IconButton

@Composable
fun AppLockPage(
    container: AppContainer,
    onBack: () -> Unit,
) {
    val settings by container.settingsStore.settings.collectAsState()
    var hasPin by remember { mutableStateOf(container.authStore.hasPin) }
    var pin by remember { mutableStateOf("") }
    var confirmation by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var confirmDisable by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val lockEnabledMessage = stringResource(Res.string.application_lock_enabled)
    val lockDisabledMessage = stringResource(Res.string.application_lock_disabled)
    val setPinFailedMessage = stringResource(Res.string.failed_to_set_pin)
    val testReason = stringResource(Res.string.test_venera_application_lock)
    val authenticationSuccess = stringResource(Res.string.system_authentication_succeeded)
    val authenticationFailed = stringResource(Res.string.system_authentication_was_cancelled_or_failed)
    val authenticationUnavailable = stringResource(Res.string.system_authentication_is_unavailable_on_this_platform)
    AppFeedbackEffect(message) { message = null }
    AppConfirmDialog(
        show = confirmDisable,
        title = stringResource(Res.string.disable_application_lock),
        message = stringResource(Res.string.disable_application_lock_and_remove_the_saved_pin),
        destructive = true,
        onDismissRequest = { confirmDisable = false },
        onConfirm = {
            confirmDisable = false
            if (busy) return@AppConfirmDialog
            busy = true
            scope.launch {
                try {
                    container.settingsStore.update { it.copy(authorizationRequired = false) }
                    container.authStore.clearPin()
                    hasPin = false
                    message = lockDisabledMessage
                } catch (throwable: Throwable) {
                    currentCoroutineContext().ensureActive()
                    AppLogger.warning("AppLockPage", "Failed to disable application lock", throwable)
                    message = throwable.message ?: setPinFailedMessage
                } finally {
                    busy = false
                }
            }
        },
    )
    PageScaffold(
        title = stringResource(Res.string.application_lock),
        onBack = onBack,
        isContentScrolled = listState.canScrollBackward,
    ) { padding ->
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().imePadding(),
            contentPadding =
                PaddingValues(
                    start = 16.dp,
                    top = padding.calculateTopPadding() + 8.dp,
                    end = 16.dp,
                    bottom = padding.calculateBottomPadding() + 24.dp,
                ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    BasicComponent(
                        title =
                            if (settings.authorizationRequired) {
                                stringResource(Res.string.application_lock_enabled)
                            } else {
                                stringResource(Res.string.application_lock_disabled)
                            },
                        summary =
                            if (hasPin) {
                                stringResource(
                                    Res.string.system_authentication_is_preferred_and_pin_is_always_available_as_a_fallback,
                                )
                            } else {
                                stringResource(Res.string.set_a_pin_with_at_least_four_digits_before_enabling_the_lock)
                            },
                    )
                }
            }
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    SettingsInputCard(
                        title = stringResource(Res.string.set_pin),
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(bottom = 4.dp),
                        endActions = {
                            IconButton(
                                enabled = pin.length >= 4 && pin == confirmation && !busy,
                                onClick = {
                                    if (busy) return@IconButton
                                    busy = true
                                    scope.launch {
                                        try {
                                            container.authStore.setPin(pin)
                                            container.settingsStore.update { it.copy(authorizationRequired = true) }
                                            hasPin = true
                                            pin = ""
                                            confirmation = ""
                                            message = lockEnabledMessage
                                        } catch (throwable: Throwable) {
                                            currentCoroutineContext().ensureActive()
                                            AppLogger.warning("AppLockPage", "Failed to save PIN", throwable)
                                            message = throwable.message ?: setPinFailedMessage
                                        } finally {
                                            busy = false
                                        }
                                    }
                                },
                            ) {
                                Icon(
                                    MiuixIcons.Symbol.Ok.vector,
                                    contentDescription =
                                        localizedString(if (hasPin) "Change PIN and enable" else "Set PIN and enable"),
                                )
                            }
                        },
                    ) {
                        TextField(
                            value = pin,
                            onValueChange = { value -> pin = value.filter(Char::isDigit).take(12) },
                            modifier = Modifier.fillMaxWidth(),
                            label = localizedString(if (hasPin) "New PIN" else "PIN"),
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        )
                        TextField(
                            value = confirmation,
                            onValueChange = { value -> confirmation = value.filter(Char::isDigit).take(12) },
                            modifier = Modifier.fillMaxWidth(),
                            label = stringResource(Res.string.confirm_pin),
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        )
                    }
                }
            }
            if (hasPin) {
                item {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        ArrowPreference(
                            title = stringResource(Res.string.test_system_authentication),
                            enabled = !busy,
                            summary =
                                stringResource(
                                    Res.string.android_windows_and_macos_use_system_authentication_when_available_pin_remains_a_4ac42fd0,
                                ),
                            onClick = {
                                if (!busy) {
                                    busy = true
                                    scope.launch {
                                        try {
                                            message =
                                                when (container.platformServices.authenticate(testReason)) {
                                                    AuthenticationResult.Success -> authenticationSuccess
                                                    AuthenticationResult.Failed -> authenticationFailed
                                                    AuthenticationResult.Unavailable -> authenticationUnavailable
                                                }
                                        } catch (throwable: Throwable) {
                                            currentCoroutineContext().ensureActive()
                                            AppLogger.warning("AppLockPage", "Authentication failed", throwable)
                                            message = throwable.message ?: authenticationFailed
                                        } finally {
                                            busy = false
                                        }
                                    }
                                }
                            },
                        )
                        BasicComponent(
                            title = stringResource(Res.string.disable_application_lock_and_remove_pin),
                            titleColor = BasicComponentDefaults.titleColor(color = MiuixTheme.colorScheme.error),
                            enabled = !busy,
                            onClick = { confirmDisable = true },
                        )
                    }
                }
            }
        }
    }
}
