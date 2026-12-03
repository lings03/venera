package com.lings.venera.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

@Serializable
data class ComicSourceInfo(
    val key: String,
    val name: String,
    val version: String,
    val fileName: String,
    val enabled: Boolean = true,
    val minAppVersion: String? = null,
    val updateUrl: String? = null,
    val description: String? = null,
    val hasAccount: Boolean = false,
    val hasSearch: Boolean = false,
    val hasFavorites: Boolean = false,
    val hasCategories: Boolean = false,
    val hasRanking: Boolean = false,
    val hasComicLike: Boolean = false,
    val hasComments: Boolean = false,
    val hasSendComment: Boolean = false,
    val hasChapterComments: Boolean = false,
    val hasSendChapterComment: Boolean = false,
    val hasCommentLike: Boolean = false,
    val hasCommentVote: Boolean = false,
    val hasStarRating: Boolean = false,
    val hasThumbnails: Boolean = false,
    val hasArchiveDownload: Boolean = false,
    val enableTagsSuggestions: Boolean = false,
    val enableTagsTranslate: Boolean = false,
    val idMatcher: String? = null,
    val linkDomains: List<String> = emptyList(),
    val account: SourceAccountDefinition? = null,
    val favorites: SourceFavoritesDefinition? = null,
    val explorePages: List<ExplorePageDefinition> = emptyList(),
    val settings: List<SourceSettingDefinition> = emptyList(),
    val translation: Map<String, Map<String, String>> = emptyMap(),
    val isBuiltIn: Boolean = false,
)

@Serializable
data class SourceAccountDefinition(
    val supportsPasswordLogin: Boolean = false,
    val loginWebsite: String? = null,
    val registerWebsite: String? = null,
    val cookieFields: List<String> = emptyList(),
)

@Serializable
data class SourceAccountInfoItem(
    val index: Int,
    val title: String,
    val data: String? = null,
    val hasAction: Boolean = false,
)

@Serializable
data class SourceFavoritesDefinition(
    val multiFolder: Boolean = false,
    val isOldToNewSort: Boolean? = null,
    val singleFolderForSingleComic: Boolean = false,
    val allFavoritesId: String? = null,
    val canAddFolder: Boolean = false,
    val canDeleteFolder: Boolean = false,
)

@Serializable
data class ExplorePageDefinition(
    val title: String,
    val type: String,
    val index: Int,
)

@Serializable
data class ExploreSection(
    val title: String,
    val comics: List<Comic>,
    val viewMore: PageJumpTarget? = null,
)

@Serializable
data class ExplorePageContent(
    val sections: List<ExploreSection> = emptyList(),
    val comics: List<Comic> = emptyList(),
    val next: String? = null,
    val maxPage: Int? = null,
    val usesNext: Boolean = false,
)

@Serializable
data class ComicPage(
    val comics: List<Comic>,
    val next: String? = null,
    val maxPage: Int? = null,
    val usesNext: Boolean = false,
)

@Serializable
data class SelectOption(
    val value: String,
    val label: String,
)

@Serializable
data class OptionGroup(
    val label: String = "",
    val type: String = "select",
    val options: List<SelectOption>,
    val defaultValue: JsonElement? = null,
    val showWhen: List<String>? = null,
    val notShowWhen: List<String>? = null,
)

@Serializable
data class CategoryItem(
    val label: String,
    val target: PageJumpTarget,
)

@Serializable
data class CategoryPart(
    val name: String,
    val type: String,
    val categories: List<CategoryItem>,
    val randomNumber: Int? = null,
)

@Serializable
data class CategoryDefinition(
    val title: String,
    val parts: List<CategoryPart>,
    val enableRankingPage: Boolean = false,
)

@Serializable
data class SourceSettingDefinition(
    val key: String,
    val title: String,
    val type: String,
    val defaultValue: JsonElement? = null,
    val options: List<SelectOption> = emptyList(),
    val validator: String? = null,
    val buttonText: String? = null,
)

@Serializable
data class NetworkFavoriteFolder(
    val id: String,
    val name: String,
    val isSelected: Boolean = false,
)

@Serializable
data class ArchiveInfo(
    val id: String,
    val title: String,
    val description: String = "",
)

@Serializable
data class ThumbnailPage(
    val images: List<String>,
    val next: String? = null,
)

@Serializable
data class CommentPage(
    val comments: List<Comment>,
    val maxPage: Int? = null,
)

@Serializable
data class SourceIndexEntry(
    val name: String,
    val key: String,
    val version: String,
    val fileName: String? = null,
    val url: String? = null,
    val description: String? = null,
)
