package com.lings.venera.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.lings.venera.ui.LocalNavigationPageVisible

@Composable
fun AppBackHandler(
    enabled: Boolean = true,
    onBack: () -> Unit,
) {
    val state = rememberNavigationEventState(currentInfo = NavigationEventInfo.None)
    val currentOnBack by rememberUpdatedState(onBack)
    NavigationBackHandler(
        state = state,
        isBackEnabled = enabled && LocalNavigationPageVisible.current,
        onBackCancelled = {},
        onBackCompleted = { currentOnBack() },
    )
}
