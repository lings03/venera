package com.lings.venera.data

import com.lings.venera.model.HistoryItem
import com.lings.venera.model.LocalComic
import com.lings.venera.model.ReadLaterItem
import com.lings.venera.settings.AppSettings

data class HomeDashboardSnapshot(
    val histories: List<HistoryItem>,
    val historyCount: Long,
    val localComics: List<LocalComic>,
    val localComicCount: Long,
    val readLater: List<ReadLaterItem>,
    val readLaterCount: Long,
    val imageFavoriteStatistics: HomeImageFavoriteStatistics,
    val imageFavoriteCount: Long,
    val followedUpdateCount: Long,
    val storedSources: List<StoredComicSource>,
)

fun AppDatabase.loadHomeDashboardSnapshot(settings: AppSettings): HomeDashboardSnapshot {
    val recentHistories = history.recentNow(HOME_HISTORY_LIMIT)
    val recentLocalComics = localComics.recentNow(HOME_LIBRARY_LIMIT)
    val recentReadLater = readLater.recentNow(HOME_LIBRARY_LIMIT)
    val imageStatistics =
        if (settings.showImageFavoritesChart) {
            imageFavorites.homeStatisticsNow(settings.imageFavoritesDisplayType)
        } else {
            HomeImageFavoriteStatistics(itemCount = imageFavorites.countNow())
        }
    return HomeDashboardSnapshot(
        histories = recentHistories,
        historyCount = recentHistories.knownCountOrElse(HOME_HISTORY_LIMIT, history::countNow),
        localComics = recentLocalComics,
        localComicCount = recentLocalComics.knownCountOrElse(HOME_LIBRARY_LIMIT, localComics::countNow),
        readLater = recentReadLater,
        readLaterCount = recentReadLater.knownCountOrElse(HOME_LIBRARY_LIMIT, readLater::countNow),
        imageFavoriteStatistics = imageStatistics,
        imageFavoriteCount = imageStatistics.itemCount,
        followedUpdateCount = favorites.followedUpdateCountNow(settings),
        storedSources = sources.all(),
    )
}

private inline fun List<*>.knownCountOrElse(
    limit: Long,
    count: () -> Long,
): Long = if (size < limit) size.toLong() else count()

const val HOME_HISTORY_LIMIT = 20L
const val HOME_LIBRARY_LIMIT = 12L
