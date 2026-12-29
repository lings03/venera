package com.lings.venera.ui

import com.lings.venera.model.Comic
import com.lings.venera.model.ComicDetails
import com.lings.venera.model.LocalComic

sealed interface AppRoute {
    data object About : AppRoute

    data object OpenSourceLicenses : AppRoute

    data object Settings : AppRoute

    data class Setting(
        val page: AppRoute,
        val section: Int,
        val title: String,
    ) : AppRoute

    data object Sources : AppRoute

    data object SourceRepositories : AppRoute

    data object History : AppRoute

    data object ReadingStatistics : AppRoute

    data object ReadLater : AppRoute

    data object FollowUpdates : AppRoute

    data object Collections : AppRoute

    data class CollectionEdit(
        val collectionId: String,
    ) : AppRoute

    data object LocalComics : AppRoute

    data class LocalDetails(
        val comic: LocalComic,
    ) : AppRoute

    data object ImageFavorites : AppRoute

    data object Downloads : AppRoute

    data object Logs : AppRoute

    data object Debug : AppRoute

    data object Backup : AppRoute

    data object ComicArchive : AppRoute

    data object AppLock : AppRoute

    data object ReaderSettings : AppRoute

    data object SpecialReaderSettings : AppRoute

    data object ReaderKeyBindings : AppRoute

    data class SourceReaderSettings(
        val sourceKey: String,
    ) : AppRoute

    data object GeneralSettings : AppRoute

    data class ComicReaderSettings(
        val comicId: String,
        val sourceKey: String,
        val comicTitle: String? = null,
    ) : AppRoute

    data object NetworkSettings : AppRoute

    data object AppearanceSettings : AppRoute

    data object ContentSettings : AppRoute

    data class ContentSettingsDetail(
        val destination: ContentSettingsDestination,
    ) : AppRoute

    enum class ContentSettingsDestination {
        ExplorePages,
        CategoryPages,
        FavoritePages,
        SearchSources,
        BlockedWords,
        BlockedTags,
        BlockedCommentWords,
    }

    data class Search(
        val sourceKey: String? = null,
        val initialQuery: String = "",
        val initialOptions: List<String> = emptyList(),
    ) : AppRoute

    data class Details(
        val comic: Comic,
    ) : AppRoute

    data class ComicCover(
        val details: ComicDetails,
    ) : AppRoute

    data class Reader(
        val details: ComicDetails,
        val chapterId: String,
        val initialPage: Int = 0,
        val showEntryLoadingHero: Boolean = false,
    ) : AppRoute

    data class LocalReader(
        val comic: LocalComic,
        val chapterId: String? = null,
        val initialPage: Int = 0,
        val showEntryLoadingHero: Boolean = false,
    ) : AppRoute

    data class Explore(
        val sourceKey: String,
        val pageIndex: Int,
        val title: String,
    ) : AppRoute

    data class Categories(
        val sourceKey: String,
    ) : AppRoute

    data class CategoryComics(
        val sourceKey: String,
        val category: String,
        val parameter: String? = null,
        val title: String = category,
        val initialOptions: List<String> = emptyList(),
    ) : AppRoute

    data class Ranking(
        val sourceKey: String,
    ) : AppRoute

    data class FavoriteFolder(
        val name: String,
    ) : AppRoute

    data object FavoriteFolders : AppRoute

    data class NetworkFavorites(
        val sourceKey: String,
        val folderId: String? = null,
        val title: String = "Network Favorites",
    ) : AppRoute

    data class NetworkFavoriteEdit(
        val details: ComicDetails,
    ) : AppRoute

    data class Comments(
        val details: ComicDetails,
        val chapterId: String? = null,
    ) : AppRoute

    data class SourceSettings(
        val sourceKey: String,
    ) : AppRoute

    data class SourceCodeEditor(
        val sourceKey: String,
    ) : AppRoute

    data class SourceLogin(
        val sourceKey: String,
    ) : AppRoute
}
