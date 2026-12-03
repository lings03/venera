package com.lings.venera.source

import com.lings.venera.core.AppResult
import com.lings.venera.core.JavaScriptRuntime
import com.lings.venera.data.AppDatabase
import com.lings.venera.data.DatabaseCookieStorage
import com.lings.venera.network.NetworkClient
import com.lings.venera.settings.SettingsStore
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okio.FileSystem
import okio.Path.Companion.toOkioPath
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class SourceDialogSchedulingTest {
    @Test
    fun sourceRecoversAfterCancelledJavaScriptHasAnInfiniteFinally() =
        runBlocking<Unit> {
            withTimeout(5_000) {
                withService { service, _, events ->
                    val evaluation =
                        async {
                            service.evaluateJavaScript(
                                "(async () => { try { await UI.showInputDialog('Name'); } finally { while (true) {} } })()",
                            )
                        }
                    val dialog = assertIs<SourceUiEvent.Input>(events.receive())
                    evaluation.cancelAndJoin()
                    assertTrue(evaluation.isCancelled)
                    assertEquals(dialog.id, assertIs<SourceUiEvent.Dismissed>(events.receive()).id)
                    assertEquals(
                        "recovered",
                        assertIs<AppResult.Success<String>>(service.evaluateJavaScript("'recovered'")).value,
                    )
                }
            }
        }

    @Test
    fun pendingDialogYieldsTheNativeLaneAndSelectedActionRuns() =
        runBlocking<Unit> {
            withTimeout(5_000) {
                withService { service, ui, events ->
                    val evaluation =
                        async {
                            service.evaluateJavaScript(
                                """
                                (async () => {
                                  let result = "not selected";
                                  await UI.showDialog("Choose", "A choice", [{
                                    text: "Select",
                                    callback: async () => { result = "selected"; }
                                  }]);
                                  return result;
                                })()
                                """.trimIndent(),
                            )
                        }
                    val dialog = assertIs<SourceUiEvent.Dialog>(events.receive())
                    JavaScriptRuntime.create().use { other ->
                        assertEquals("available", other.evaluate<String>("'available'"))
                    }
                    ui.respond(dialog, 0)
                    assertEquals("selected", assertIs<AppResult.Success<String>>(evaluation.await()).value)
                }
            }
        }

    @Test
    fun inputValidatorReceivesTextAndCanRetry() =
        runBlocking<Unit> {
            withTimeout(5_000) {
                withService { service, ui, events ->
                    val evaluation =
                        async {
                            service.evaluateJavaScript(
                                """
                                UI.showInputDialog("Name", value => {
                                  if (typeof value !== "string") throw new Error("Validator did not receive text");
                                  return value === "accepted" ? null : "Try again";
                                })
                                """.trimIndent(),
                            )
                        }
                    ui.respond(assertIs<SourceUiEvent.Input>(events.receive()), "rejected")
                    assertEquals("Try again", assertIs<SourceUiEvent.Message>(events.receive()).message)
                    ui.respond(assertIs<SourceUiEvent.Input>(events.receive()), "accepted")
                    assertEquals("accepted", assertIs<AppResult.Success<String>>(evaluation.await()).value)
                }
            }
        }

    @Test
    fun cancellingSelectionDismissesTheDialogAndKeepsSourceUsable() =
        runBlocking<Unit> {
            withTimeout(5_000) {
                withService { service, ui, events ->
                    val cancelled =
                        async {
                            service.evaluateJavaScript("UI.showSelectDialog('Choose', ['first', 'second'], 0)")
                        }
                    val dialog = assertIs<SourceUiEvent.Select>(events.receive())
                    cancelled.cancelAndJoin()
                    assertEquals(dialog.id, assertIs<SourceUiEvent.Dismissed>(events.receive()).id)

                    val next =
                        async {
                            service.evaluateJavaScript("UI.showSelectDialog('Choose again', ['first', 'second'], 0)")
                        }
                    ui.respond(assertIs<SourceUiEvent.Select>(events.receive()), 1)
                    assertEquals("1", assertIs<AppResult.Success<String>>(next.await()).value)
                }
            }
        }

    @Test
    fun closingSourceDismissesPendingInputWithoutBlocking() =
        runBlocking<Unit> {
            withTimeout(5_000) {
                withService { service, _, events ->
                    val evaluation = async { service.evaluateJavaScript("UI.showInputDialog('Name')") }
                    val dialog = assertIs<SourceUiEvent.Input>(events.receive())
                    withContext(Dispatchers.Default) { service.close() }
                    evaluation.join()
                    assertTrue(evaluation.isCancelled)
                    assertEquals(dialog.id, assertIs<SourceUiEvent.Dismissed>(events.receive()).id)
                    JavaScriptRuntime.create().use { other ->
                        assertEquals("available", other.evaluate<String>("'available'"))
                    }
                }
            }
        }

    private suspend fun withService(
        block: suspend (ComicSourceService, SourceUiController, Channel<SourceUiEvent>) -> Unit,
    ) = coroutineScope {
        val root =
            withContext(Dispatchers.IO) {
                Files.createTempDirectory("venera-source-dialog-qa").toFile().toOkioPath()
            }
        val platform = TestPlatformServices(root)
        val fileSystem = FileSystem.SYSTEM
        val database = AppDatabase(platform.createDatabaseDriver())
        val settings = SettingsStore(fileSystem, root).also { it.load() }
        val cookies = DatabaseCookieStorage(database.database)
        val network = NetworkClient(cookies, settings.settings.value)
        val ui = SourceUiController().also { it.attach() }
        val events = Channel<SourceUiEvent>(Channel.UNLIMITED)
        val collector = launch(start = CoroutineStart.UNDISPATCHED) { ui.events.collect { events.send(it) } }
        val service = createComicSourceService(platform, fileSystem, network, database.sources, settings, ui)
        try {
            service.initialize()
            block(service, ui, events)
        } finally {
            service.close()
            collector.cancelAndJoin()
            events.cancel()
            ui.detach()
            network.close()
            cookies.close()
            database.close()
            fileSystem.deleteRecursively(root)
        }
    }
}
