package com.lings.venera.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.lings.venera.AppContainer
import com.lings.venera.core.AppJson
import com.lings.venera.core.AppLogger
import com.lings.venera.generated.resources.Res
import com.lings.venera.generated.resources.back
import com.lings.venera.generated.resources.cancel
import com.lings.venera.generated.resources.checking
import com.lings.venera.generated.resources.cloudflare_verification_is_not_complete
import com.lings.venera.generated.resources.comic_source
import com.lings.venera.generated.resources.copied
import com.lings.venera.generated.resources.copy_link
import com.lings.venera.generated.resources.done
import com.lings.venera.generated.resources.next
import com.lings.venera.generated.resources.open_in_browser
import com.lings.venera.generated.resources.preparing_browser
import com.lings.venera.generated.resources.reload
import com.lings.venera.generated.resources.retry
import com.lings.venera.generated.resources.webview_is_not_available
import com.lings.venera.platform.WebViewRuntimeState
import com.lings.venera.source.SourceUiEvent
import com.lings.venera.ui.vector
import com.multiplatform.webview.web.WebView
import com.multiplatform.webview.web.WebViewNavigator
import com.multiplatform.webview.web.rememberWebViewNavigator
import com.multiplatform.webview.web.rememberWebViewState
import io.ktor.util.date.GMTDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.SnackbarHost
import top.yukonga.miuix.kmp.basic.SnackbarHostState
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Back
import top.yukonga.miuix.kmp.icon.symbol.Close1
import top.yukonga.miuix.kmp.icon.symbol.Copy
import top.yukonga.miuix.kmp.icon.symbol.Forward
import top.yukonga.miuix.kmp.icon.symbol.Link
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.window.WindowBottomSheet
import kotlin.coroutines.resume
import kotlin.time.Duration.Companion.seconds
import com.multiplatform.webview.cookie.Cookie as WebViewCookie
import com.multiplatform.webview.web.LoadingState as WebViewLoadingState
import io.ktor.http.Cookie as KtorCookie

@Composable
internal fun CloudflareWebViewDialog(
    container: AppContainer,
    event: SourceUiEvent.WebVerification,
    onVerified: () -> Unit,
    onCancel: () -> Unit,
) {
    val runtimeState by
        container.platformServices.webViewRuntimeState.collectAsState(initial = WebViewRuntimeState.Idle)
    val state = rememberWebViewState(event.url)
    val navigator = rememberWebViewNavigator()
    val scope = rememberCoroutineScope()
    var cookiesPrepared by remember(event.id) { mutableStateOf(false) }
    var checking by remember(event.id) { mutableStateOf(false) }
    var completed by remember(event.id) { mutableStateOf(false) }
    var message by remember(event.id) { mutableStateOf<String?>(null) }
    val snackbarHostState = remember(event.id) { SnackbarHostState() }

    LaunchedEffect(message) {
        val currentMessage = message ?: return@LaunchedEffect
        snackbarHostState.newestSnackbarData()?.dismiss()
        message = null
        snackbarHostState.showSnackbar(currentMessage)
    }

    suspend fun saveSessionAndCheck(): Boolean {
        if (checking || completed) return completed
        checking = true
        return try {
            val currentUrl = state.lastLoadedUrl ?: event.url
            val cookies = state.cookieManager.getCookies(currentUrl)
            container.networkClient.setCookies(currentUrl, cookies.map(WebViewCookie::toKtorCookieForHost))
            val clearance = cookies.any { cookie -> cookie.name.equals("cf_clearance", ignoreCase = true) }
            if (clearance) {
                readUserAgent(navigator)?.let { userAgent ->
                    container.networkClient.setWebViewUserAgent(userAgent)
                    container.implicitDataStore.put("ua", JsonPrimitive(userAgent))
                }
                completed = true
                onVerified()
            } else {
                message = getString(Res.string.cloudflare_verification_is_not_complete)
            }
            clearance
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (throwable: Throwable) {
            AppLogger.warning("Web verification", "Failed to save verification session", throwable)
            message = getString(Res.string.cloudflare_verification_is_not_complete)
            false
        } finally {
            checking = false
        }
    }

    LaunchedEffect(event.id) { container.platformServices.prepareWebViewRuntime() }
    LaunchedEffect(runtimeState, event.id) {
        if (runtimeState != WebViewRuntimeState.Ready || cookiesPrepared) return@LaunchedEffect
        try {
            container.networkClient.getCookies(event.url).forEach { cookie ->
                state.cookieManager.setCookie(event.url, cookie.toWebViewCookieForHost())
            }
        } catch (throwable: Throwable) {
            currentCoroutineContext().ensureActive()
            AppLogger.warning("Web verification", "Failed to prepare browser cookies", throwable)
        }
        cookiesPrepared = true
    }
    LaunchedEffect(state.lastLoadedUrl, state.loadingState, cookiesPrepared) {
        if (cookiesPrepared && state.loadingState is WebViewLoadingState.Finished) {
            saveSessionAndCheck()
        }
    }

    val contentHeight = LocalWindowInfo.current.containerDpSize.height * 0.75f
    WindowBottomSheet(
        show = true,
        title = stringResource(Res.string.comic_source),
        onDismissRequest = onCancel,
        enableNestedScroll = false,
        insideMargin = DpSize(16.dp, 8.dp),
        startAction = {
            IconButton(onClick = onCancel) {
                Icon(MiuixIcons.Symbol.Close1.vector, contentDescription = stringResource(Res.string.cancel))
            }
        },
        endAction = {
            if (runtimeState == WebViewRuntimeState.Ready && cookiesPrepared) {
                TextButton(
                    text = stringResource(if (checking) Res.string.checking else Res.string.done),
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    enabled = !checking,
                    onClick = { scope.launch { saveSessionAndCheck() } },
                )
            }
        },
    ) {
        Box(modifier = Modifier.fillMaxWidth().height(contentHeight)) {
            when (val runtime = runtimeState) {
                WebViewRuntimeState.Idle -> {
                    LoadingState(message = stringResource(Res.string.preparing_browser))
                }

                is WebViewRuntimeState.Preparing -> {
                    val progress = runtime.progress?.let { " " + it.toInt() + "%" }.orEmpty()
                    LoadingState(message = stringResource(Res.string.preparing_browser) + progress)
                }

                is WebViewRuntimeState.Failed -> {
                    MessageState(
                        title = stringResource(Res.string.webview_is_not_available),
                        message = runtime.message,
                        action = {
                            TextButton(
                                text = stringResource(Res.string.retry),
                                colors = ButtonDefaults.textButtonColorsPrimary(),
                                onClick = { scope.launch { container.platformServices.prepareWebViewRuntime() } },
                            )
                        },
                    )
                }

                WebViewRuntimeState.Ready -> {
                    if (!cookiesPrepared) {
                        LoadingState(message = stringResource(Res.string.preparing_browser))
                    } else {
                        Column(modifier = Modifier.fillMaxSize()) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                            ) {
                                IconButton(onClick = navigator::navigateBack, enabled = navigator.canGoBack) {
                                    Icon(
                                        MiuixIcons.Symbol.Back.vector,
                                        contentDescription = stringResource(Res.string.back),
                                    )
                                }
                                IconButton(onClick = navigator::navigateForward, enabled = navigator.canGoForward) {
                                    Icon(
                                        MiuixIcons.Symbol.Forward.vector,
                                        contentDescription = stringResource(Res.string.next),
                                    )
                                }
                                IconButton(onClick = navigator::reload) {
                                    Icon(
                                        MiuixIcons.Symbol.Refresh.vector,
                                        contentDescription = stringResource(Res.string.reload),
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        scope.launch {
                                            try {
                                                container.platformServices.writeClipboardText(
                                                    state.lastLoadedUrl ?: event.url,
                                                )
                                                message = getString(Res.string.copied)
                                            } catch (cancellation: CancellationException) {
                                                throw cancellation
                                            } catch (throwable: Throwable) {
                                                AppLogger.warning(
                                                    "Web verification",
                                                    "Failed to copy verification URL",
                                                    throwable,
                                                )
                                            }
                                        }
                                    },
                                ) {
                                    Icon(
                                        MiuixIcons.Symbol.Copy.vector,
                                        contentDescription = stringResource(Res.string.copy_link),
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        container.platformServices.openUrl(state.lastLoadedUrl ?: event.url)
                                    },
                                ) {
                                    Icon(
                                        MiuixIcons.Symbol.Link.vector,
                                        contentDescription = stringResource(Res.string.open_in_browser),
                                    )
                                }
                            }
                            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                                WebView(state = state, navigator = navigator, modifier = Modifier.fillMaxSize())
                                if (state.isLoading || checking) {
                                    InfiniteProgressIndicator(modifier = Modifier.padding(16.dp), size = 28.dp)
                                }
                            }
                        }
                    }
                }
            }
            SnackbarHost(state = snackbarHostState, modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp))
        }
    }
}

private suspend fun readUserAgent(navigator: WebViewNavigator): String? =
    withTimeoutOrNull(3.seconds) {
        suspendCancellableCoroutine { continuation ->
            navigator.evaluateJavaScript("JSON.stringify(navigator.userAgent);") { rawValue ->
                val value =
                    (runCatching { AppJson.parseToJsonElement(rawValue) }.getOrNull() as? JsonPrimitive)
                        ?.contentOrNull
                        ?.takeIf(String::isNotBlank)
                if (continuation.isActive) continuation.resume(value)
            }
        }
    }

private fun KtorCookie.toWebViewCookieForHost(): WebViewCookie =
    WebViewCookie(
        name = name,
        value = value,
        domain = domain,
        path = path,
        expiresDate = expires?.timestamp,
        isSecure = secure,
        isHttpOnly = httpOnly,
        maxAge = maxAge?.toLong(),
    )

private fun WebViewCookie.toKtorCookieForHost(): KtorCookie =
    KtorCookie(
        name = name,
        value = value,
        domain = domain,
        path = path ?: "/",
        expires = expiresDate?.let(::GMTDate),
        secure = isSecure == true,
        httpOnly = isHttpOnly == true,
        maxAge = maxAge?.coerceAtMost(Int.MAX_VALUE.toLong())?.toInt(),
    )
