package com.lings.venera.source

import com.lings.venera.core.AppResult
import com.lings.venera.model.ArchiveInfo
import com.lings.venera.model.CategoryDefinition
import com.lings.venera.model.ComicDetails
import com.lings.venera.model.ComicKey
import com.lings.venera.model.ComicPage
import com.lings.venera.model.ComicSourceInfo
import com.lings.venera.model.CommentPage
import com.lings.venera.model.ExplorePageContent
import com.lings.venera.model.ImageLoadingConfig
import com.lings.venera.model.NetworkFavoriteFolder
import com.lings.venera.model.OptionGroup
import com.lings.venera.model.SelectOption
import com.lings.venera.model.SourceAccountInfoItem
import com.lings.venera.model.SourceIndexEntry
import com.lings.venera.model.ThumbnailPage
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

interface ComicSourceService : AutoCloseable {
    val sources: StateFlow<List<ComicSourceInfo>>
    val availableUpdates: StateFlow<Map<String, SourceIndexEntry>>
    val repositoryCatalogs: StateFlow<List<RepositoryCatalog>>
    val sourceBindings: StateFlow<Map<String, SourceBindingState>>

    suspend fun refreshRepositories(): List<RepositoryCatalog>

    suspend fun saveRepository(repositoryId: String? = null, name: String, url: String): AppResult<SourceRepository>

    suspend fun setRepositoryEnabled(id: String, enabled: Boolean): AppResult<Unit>

    suspend fun removeRepository(id: String): AppResult<Unit>

    suspend fun bindSource(sourceKey: String, candidate: SourceCatalogEntry): AppResult<Unit>

    suspend fun initialize()

    suspend fun reload()

    suspend fun loadIndex(url: String): AppResult<List<SourceIndexEntry>>

    suspend fun install(entry: SourceIndexEntry, indexUrl: String): AppResult<ComicSourceInfo>

    suspend fun installCode(fileName: String, code: String): AppResult<ComicSourceInfo>

    suspend fun saveSourceCode(sourceKey: String, code: String): AppResult<ComicSourceInfo>

    suspend fun sourceCode(sourceKey: String): AppResult<String>

    suspend fun update(sourceKey: String): AppResult<ComicSourceInfo>

    suspend fun remove(sourceKey: String): AppResult<Unit>

    suspend fun setEnabled(sourceKey: String, enabled: Boolean)

    suspend fun explore(
        sourceKey: String,
        pageIndex: Int,
        page: Int = 1,
        next: String? = null,
    ): AppResult<ExplorePageContent>

    suspend fun search(
        sourceKey: String,
        keyword: String,
        options: List<String> = emptyList(),
        page: Int = 1,
        next: String? = null,
    ): AppResult<ComicPage>

    suspend fun searchOptions(sourceKey: String): AppResult<List<OptionGroup>>

    suspend fun loadDetails(sourceKey: String, comicId: String): AppResult<ComicDetails>

    suspend fun loadPages(
        sourceKey: String,
        comicId: String,
        chapterId: String,
    ): AppResult<List<String>>

    suspend fun imageLoadingConfig(
        sourceKey: String,
        imageKey: String,
        comicId: String,
        chapterId: String,
    ): AppResult<ImageLoadingConfig>

    /** [comicId] is the owning comic when the caller knows it; sources receive it as a second argument. */
    suspend fun thumbnailLoadingConfig(
        sourceKey: String,
        imageKey: String,
        comicId: String? = null,
    ): AppResult<ImageLoadingConfig>

    suspend fun processImageResponse(
        sourceKey: String,
        callbackId: String,
        response: ByteArray,
    ): AppResult<ByteArray>

    suspend fun recoverImageLoadingConfig(
        sourceKey: String,
        callbackId: String,
        fallbackUrl: String,
    ): AppResult<ImageLoadingConfig?>

    suspend fun releaseImageCallbacks(
        sourceKey: String,
        callbackIds: Collection<String>,
    )

    suspend fun loadThumbnails(
        sourceKey: String,
        comicId: String,
        next: String? = null,
    ): AppResult<ThumbnailPage>

    fun cachedCategory(sourceKey: String): CategoryDefinition?

    suspend fun category(
        sourceKey: String,
        refresh: Boolean = false,
    ): AppResult<CategoryDefinition>

    suspend fun categoryComics(
        sourceKey: String,
        category: String,
        parameter: String? = null,
        options: List<String> = emptyList(),
        page: Int = 1,
    ): AppResult<ComicPage>

    suspend fun categoryOptions(
        sourceKey: String,
        category: String,
        parameter: String? = null,
    ): AppResult<List<OptionGroup>>

    suspend fun ranking(
        sourceKey: String,
        option: String,
        page: Int = 1,
        next: String? = null,
    ): AppResult<ComicPage>

    suspend fun rankingOptions(sourceKey: String): AppResult<List<SelectOption>>

    suspend fun comments(
        sourceKey: String,
        comicId: String,
        subId: String? = null,
        page: Int = 1,
        replyTo: String? = null,
        chapterId: String? = null,
    ): AppResult<CommentPage>

    suspend fun sendComment(
        sourceKey: String,
        comicId: String,
        content: String,
        subId: String? = null,
        replyTo: String? = null,
        chapterId: String? = null,
    ): AppResult<Unit>

    suspend fun likeComic(
        sourceKey: String,
        comicId: String,
        liking: Boolean,
    ): AppResult<Unit>

    suspend fun likeComment(
        sourceKey: String,
        comicId: String,
        subId: String?,
        commentId: String,
        liking: Boolean,
    ): AppResult<Int?>

    suspend fun voteComment(
        sourceKey: String,
        comicId: String,
        subId: String?,
        commentId: String,
        up: Boolean,
        cancel: Boolean,
    ): AppResult<Int?>

    suspend fun rateComic(
        sourceKey: String,
        comicId: String,
        rating: Int,
    ): AppResult<Unit>

    suspend fun clickTag(
        sourceKey: String,
        namespace: String,
        tag: String,
    ): AppResult<com.lings.venera.model.PageJumpTarget?>

    suspend fun tagSuggestionSelected(
        sourceKey: String,
        namespace: String,
        tag: String,
    ): AppResult<String>

    suspend fun resolveLink(url: String): AppResult<ComicKey?>

    suspend fun archives(
        sourceKey: String,
        comicId: String,
    ): AppResult<List<ArchiveInfo>>

    suspend fun archiveDownloadUrl(
        sourceKey: String,
        comicId: String,
        archiveId: String,
    ): AppResult<String>

    suspend fun login(sourceKey: String, account: String, password: String): AppResult<Unit>

    suspend fun logout(sourceKey: String): AppResult<Unit>

    fun isLoggedIn(sourceKey: String): Boolean

    suspend fun checkWebLogin(
        sourceKey: String,
        url: String,
        title: String,
    ): AppResult<Boolean>

    suspend fun completeWebLogin(
        sourceKey: String,
        localStorage: Map<String, String> = emptyMap(),
    ): AppResult<Unit>

    suspend fun validateLoginCookies(
        sourceKey: String,
        cookies: List<String>,
    ): AppResult<Boolean>

    suspend fun accountInfoItems(sourceKey: String): AppResult<List<SourceAccountInfoItem>>

    suspend fun invokeAccountInfoItem(
        sourceKey: String,
        index: Int,
    ): AppResult<Unit>

    suspend fun favoriteFolders(
        sourceKey: String,
        comicId: String? = null,
    ): AppResult<List<NetworkFavoriteFolder>>

    suspend fun networkFavorites(
        sourceKey: String,
        folderId: String? = null,
        page: Int = 1,
        next: String? = null,
    ): AppResult<ComicPage>

    suspend fun updateNetworkFavorite(
        sourceKey: String,
        comicId: String,
        folderId: String,
        adding: Boolean,
        favoriteId: String? = null,
    ): AppResult<Unit>

    suspend fun addNetworkFavoriteFolder(
        sourceKey: String,
        name: String,
    ): AppResult<Unit>

    suspend fun deleteNetworkFavoriteFolder(
        sourceKey: String,
        folderId: String,
    ): AppResult<Unit>

    suspend fun sourceSettings(sourceKey: String): AppResult<JsonObject>

    suspend fun updateSourceSetting(
        sourceKey: String,
        settingKey: String,
        value: JsonElement,
    ): AppResult<Unit>

    suspend fun invokeSourceSettingCallback(
        sourceKey: String,
        settingKey: String,
    ): AppResult<Unit>

    suspend fun evaluateJavaScript(code: String): AppResult<String>
}
