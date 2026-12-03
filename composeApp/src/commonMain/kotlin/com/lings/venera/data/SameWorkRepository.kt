package com.lings.venera.data

import com.lings.venera.core.AppResult
import com.lings.venera.model.ComicKey
import com.lings.venera.model.ComicReference
import com.lings.venera.model.SameWorkLink
import com.lings.venera.model.isValidSameWorkPair
import com.lings.venera.model.normalizeSameWorkLinks
import com.lings.venera.settings.SettingsStore
import kotlinx.coroutines.CancellationException
import kotlin.time.Clock

/** Library metadata only; this repository intentionally has no history/download/database dependency. */
class SameWorkRepository(
    private val settingsStore: SettingsStore,
) {
    fun linksFor(key: ComicKey): List<SameWorkLink> =
        settingsStore.settings.value.sameWorkLinks
            .filter { it.other(key) != null }

    suspend fun addConfirmed(first: ComicReference, second: ComicReference): AppResult<Unit> {
        if (!isValidSameWorkPair(first.key, second.key)) return AppResult.Failure("Invalid comic pair")
        return persist {
            // SettingsStore applies this transform under its mutex, so repeated/concurrent confirmation
            // cannot lose another pair or create a reversed duplicate.
            settingsStore.update { settings ->
                settings.copy(
                    sameWorkLinks =
                        normalizeSameWorkLinks(
                            settings.sameWorkLinks +
                                SameWorkLink(first, second, Clock.System.now().toEpochMilliseconds()),
                        ),
                )
            }
        }
    }

    suspend fun removeConfirmed(linkId: String): AppResult<Unit> =
        persist {
            settingsStore.update { settings ->
                settings.copy(sameWorkLinks = settings.sameWorkLinks.filterNot { it.id == linkId })
            }
        }

    private suspend fun persist(block: suspend () -> Unit): AppResult<Unit> =
        try {
            block()
            AppResult.Success(Unit)
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            AppResult.Failure(error.message.orEmpty(), error)
        }
}
