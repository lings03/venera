package com.lings.venera.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.lings.venera.AppContainer
import com.lings.venera.generated.resources.Res
import com.lings.venera.generated.resources.cancel
import com.lings.venera.generated.resources.comic_source
import com.lings.venera.generated.resources.confirm
import com.lings.venera.generated.resources.loading
import com.lings.venera.generated.resources.ok
import com.lings.venera.generated.resources.waiting_for_comic_source
import com.lings.venera.source.SourceUiController
import com.lings.venera.source.SourceUiEvent
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.preference.RadioButtonPreference

@Composable
fun SourceUiHost(container: AppContainer) {
    val controller = container.sourceUiController
    val feedback = LocalAppFeedback.current
    val prompts = remember { mutableStateListOf<SourceUiEvent>() }
    val loading = remember { mutableStateMapOf<Long, SourceUiEvent.LoadingStarted>() }
    DisposableEffect(controller) {
        controller.attach()
        onDispose(controller::detach)
    }
    LaunchedEffect(controller) {
        controller.events.collect { event ->
            when (event) {
                is SourceUiEvent.LoadingStarted -> loading[event.id] = event
                is SourceUiEvent.LoadingFinished -> loading.remove(event.id)
                is SourceUiEvent.Dismissed -> prompts.removeAll { prompt -> prompt.id == event.id }
                is SourceUiEvent.Message -> this@LaunchedEffect.launch { feedback.show(event.message) }
                else -> prompts += event
            }
        }
    }

    prompts.firstOrNull()?.let { event ->
        SourcePromptDialog(
            event = event,
            container = container,
            controller = controller,
            onFinished = { prompts.remove(event) },
        )
    }
    if (prompts.isEmpty()) {
        loading.values.firstOrNull()?.let { event ->
            AppDialog(
                show = true,
                title = stringResource(Res.string.loading),
                onDismissRequest = {
                    if (event.onCancel != null) {
                        loading.remove(event.id)
                        controller.cancelLoadingByUser(event)
                    }
                },
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    InfiniteProgressIndicator()
                    Text(stringResource(Res.string.waiting_for_comic_source))
                }
                if (event.onCancel != null) {
                    TextButton(
                        text = stringResource(Res.string.cancel),
                        modifier = Modifier.fillMaxWidth().padding(top = 20.dp),
                        onClick = {
                            loading.remove(event.id)
                            controller.cancelLoadingByUser(event)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun SourcePromptDialog(
    event: SourceUiEvent,
    container: AppContainer,
    controller: SourceUiController,
    onFinished: () -> Unit,
) {
    fun dismiss() {
        controller.dismiss(event)
        onFinished()
    }

    if (event is SourceUiEvent.WebVerification) {
        CloudflareWebViewDialog(
            container = container,
            event = event,
            onVerified = {
                controller.respond(event, true)
                onFinished()
            },
            onCancel = ::dismiss,
        )
        return
    }

    AppDialog(
        show = true,
        title =
            when (event) {
                is SourceUiEvent.Dialog -> event.title
                is SourceUiEvent.Input -> event.title
                is SourceUiEvent.Select -> event.title
                is SourceUiEvent.Message -> stringResource(Res.string.comic_source)
                else -> ""
            }.ifBlank { stringResource(Res.string.comic_source) },
        onDismissRequest = ::dismiss,
    ) {
        Column(
            modifier =
                Modifier
                    .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            when (event) {
                is SourceUiEvent.Message -> {
                    Text(event.message)
                    TextButton(stringResource(Res.string.ok), modifier = Modifier.fillMaxWidth(), onClick = ::dismiss)
                }

                is SourceUiEvent.Dialog -> {
                    if (event.content.isNotBlank()) Text(event.content)
                    if (event.actions.isEmpty()) {
                        TextButton(
                            stringResource(Res.string.ok),
                            modifier = Modifier.fillMaxWidth(),
                            onClick = ::dismiss,
                        )
                    } else {
                        event.actions.forEachIndexed { index, action ->
                            TextButton(
                                text = action.text,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    controller.respond(event, index)
                                    onFinished()
                                },
                            )
                        }
                    }
                }

                is SourceUiEvent.Input -> {
                    val value = remember(event.id) { TextFieldState() }
                    event.image?.let { image ->
                        AsyncImage(
                            model = image,
                            contentDescription = event.title,
                            modifier = Modifier.fillMaxWidth().heightIn(max = 260.dp),
                            contentScale = ContentScale.Fit,
                        )
                    }
                    TextField(
                        state = value,
                        modifier = Modifier.fillMaxWidth(),
                        label = event.title,
                        lineLimits = TextFieldLineLimits.SingleLine,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        TextButton(
                            stringResource(Res.string.cancel),
                            modifier = Modifier.weight(1f),
                            onClick = ::dismiss,
                        )
                        TextButton(
                            stringResource(Res.string.confirm),
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.textButtonColorsPrimary(),
                            enabled = value.text.isNotBlank(),
                            onClick = {
                                controller.respond(event, value.text.toString())
                                onFinished()
                            },
                        )
                    }
                }

                is SourceUiEvent.Select -> {
                    event.options.forEachIndexed { index, option ->
                        RadioButtonPreference(
                            title = option,
                            selected = index == event.initialIndex,
                            onClick = {
                                controller.respond(event, index)
                                onFinished()
                            },
                        )
                    }
                    TextButton(
                        stringResource(Res.string.cancel),
                        modifier = Modifier.fillMaxWidth(),
                        onClick = ::dismiss,
                    )
                }

                else -> {
                    Spacer(Modifier)
                }
            }
        }
    }
}
