package com.lings.venera.data

import com.lings.venera.core.AppResult
import com.lings.venera.model.CollectionChapterOrigin
import com.lings.venera.model.CollectionMember
import com.lings.venera.model.CollectionMemberSnapshot
import com.lings.venera.model.ComicCollection
import com.lings.venera.model.ComicKey
import com.lings.venera.model.collectionChapterId
import com.lings.venera.model.collectionFollowSignature
import com.lings.venera.model.isValidCollectionMember
import com.lings.venera.model.normalized
import com.lings.venera.settings.SettingsStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.util.UUID
import kotlin.time.Clock

/** Library definitions only. Editing collections never touches original histories or downloads. */
class ComicCollectionRepository(
    private val settingsStore: SettingsStore,
    scope: CoroutineScope,
) {
    val collections: StateFlow<List<ComicCollection>> =
        settingsStore.settings
            .map { it.comicCollections }
            .distinctUntilChanged()
            .stateIn(scope, SharingStarted.Eagerly, settingsStore.settings.value.comicCollections)

    fun find(id: String): ComicCollection? =
        settingsStore.settings.value.comicCollections
            .firstOrNull { it.id == id }

    suspend fun create(
        name: String,
        members: List<CollectionMember> = emptyList(),
    ): AppResult<ComicCollection> =
        collectionResult {
            validateDraft(name, members)
            val collection = ComicCollection(UUID.randomUUID().toString(), name.trim(), members, now())
            settingsStore.update { it.copy(comicCollections = it.comicCollections + collection) }
            collection
        }

    suspend fun update(
        id: String,
        name: String,
        members: List<CollectionMember>,
        expectedRevision: Long,
    ): AppResult<ComicCollection> =
        collectionResult {
            validateDraft(name, members)
            var saved: ComicCollection? = null
            settingsStore.update { settings ->
                val current = settings.comicCollections.firstOrNull { it.id == id } ?: error("Collection was deleted")
                check(current.revision == expectedRevision) { "Collection changed. Reopen the editor and try again." }
                val latestById = current.members.associateBy { it.id }
                val nextMembers =
                    members.map { draft ->
                        require(draft.id !in current.retiredMemberIds) { "This collection member was removed" }
                        val latest = latestById[draft.id]
                        if (latest != null) {
                            require(
                                latest.reference.key == draft.reference.key,
                            ) { "A member's original comic cannot change" }
                            // A user draft only owns its label/order. Never overwrite a refresh completed meanwhile.
                            latest.copy(label = draft.label)
                        } else {
                            draft
                        }
                    }
                val nextIds = nextMembers.map { it.id }.toSet()
                val removed = current.members.map { it.id }.filterNot { it in nextIds }
                val next =
                    current.copy(
                        name = name.trim(),
                        members = nextMembers,
                        revision = current.revision + 1,
                        retiredMemberIds = (current.retiredMemberIds + removed).distinct(),
                    )
                saved = next
                settings.copy(comicCollections = settings.comicCollections.map { if (it.id == id) next else it })
            }
            requireNotNull(saved)
        }

    suspend fun delete(
        id: String,
        expectedRevision: Long,
    ): AppResult<Unit> =
        collectionResult {
            settingsStore.update { settings ->
                val current = settings.comicCollections.firstOrNull { it.id == id }
                check(current == null || current.revision == expectedRevision) { "Collection changed. Try again." }
                settings.copy(comicCollections = settings.comicCollections.filterNot { it.id == id })
            }
        }

    suspend fun mergeMemberSnapshot(
        collectionId: String,
        memberId: String,
        originalKey: ComicKey,
        snapshot: CollectionMemberSnapshot,
    ): AppResult<Unit> =
        collectionResult {
            settingsStore.update { settings ->
                settings.copy(
                    comicCollections =
                        settings.comicCollections.map { collection ->
                            if (collection.id != collectionId) return@map collection
                            collection.copy(
                                members =
                                    collection.members.map memberMap@{ member ->
                                        if (member.id != memberId ||
                                            member.reference.key != originalKey
                                        ) {
                                            return@memberMap member
                                        }
                                        val current = snapshot.normalized()
                                        val active = current.chapters.map { it.id }.toSet()
                                        val retained =
                                            (
                                                current.retainedChapters + member.snapshot?.chapters.orEmpty() +
                                                    member.snapshot?.retainedChapters.orEmpty()
                                            ).distinctBy { it.id }
                                                .filterNot { it.id in active }
                                        member.copy(
                                            reference =
                                                member.reference.copy(
                                                    title = current.title.ifBlank { member.reference.title },
                                                    cover = current.cover.ifBlank { member.reference.cover },
                                                    subtitle = current.subtitle,
                                                ),
                                            snapshot = current.copy(retainedChapters = retained),
                                        )
                                    },
                            )
                        },
                )
            }
        }

    suspend fun recordFollowSignature(
        id: String,
        signature: String,
    ): AppResult<Unit> =
        collectionResult {
            settingsStore.update { settings ->
                val current = settings.comicCollections.firstOrNull { it.id == id } ?: error("Collection was deleted")
                check(collectionFollowSignature(current) == signature) { "Collection changed during its update check" }
                settings.copy(
                    comicCollections =
                        settings.comicCollections.map { collection ->
                            if (collection.id == id) collection.copy(lastFollowSignature = signature) else collection
                        },
                )
            }
        }

    fun resolveChapter(
        collectionId: String,
        chapterId: String,
    ): AppResult<CollectionChapterOrigin> {
        val collection = find(collectionId) ?: return AppResult.Failure("Collection was deleted or is unavailable")
        if (!Regex("^cc1_[0-9a-f]{64}$").matches(chapterId)) return AppResult.Failure("Invalid collection chapter")
        collection.members.forEach { member ->
            if (!isValidCollectionMember(member) || member.id in collection.retiredMemberIds) return@forEach
            val snapshot = member.snapshot ?: return@forEach
            snapshot.chapters.firstOrNull { collectionChapterId(member, it.id) == chapterId }?.let { chapter ->
                return AppResult.Success(
                    CollectionChapterOrigin(collection.id, member.id, member.reference, chapter, false),
                )
            }
            snapshot.retainedChapters.firstOrNull { collectionChapterId(member, it.id) == chapterId }?.let { chapter ->
                return AppResult.Success(
                    CollectionChapterOrigin(collection.id, member.id, member.reference, chapter, true),
                )
            }
        }
        return AppResult.Failure("This chapter or member is no longer in the collection")
    }

    private fun validateDraft(
        name: String,
        members: List<CollectionMember>,
    ) {
        require(name.isNotBlank()) { "Enter a collection name" }
        require(members.all(::isValidCollectionMember)) { "Invalid collection member" }
        require(members.distinctBy { it.id }.size == members.size) { "Duplicate collection member identity" }
        require(
            members.distinctBy { it.reference.key }.size == members.size,
        ) { "This comic is already in the collection" }
    }
}

internal suspend inline fun <T> collectionResult(block: () -> T): AppResult<T> =
    try {
        AppResult.Success(block())
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Exception) {
        AppResult.Failure(error.message.orEmpty(), error)
    }

private fun now(): Long = Clock.System.now().toEpochMilliseconds()
