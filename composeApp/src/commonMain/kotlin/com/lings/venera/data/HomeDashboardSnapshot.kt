package com.lings.venera.data

import com.lings.venera.model.HistoryItem
import com.lings.venera.model.LocalComic
import com.lings.venera.model.ReadLaterItem
import com.lings.venera.settings.AppSettings
import com.lings.venera.settings.HomeMode
import com.lings.venera.settings.HomeSection
import com.lings.venera.settings.homeMode

data class HomeDashboardSnapshot(
    val histories: List<HistoryItem>,
    val historyCount: Long,
    val localComics: List<LocalComic>,
    val localComicCount: Long,
    val readLater: List<ReadLaterItem>,
    val readLaterCount: Long,
    val imageFavoriteCount: Long,
    val followedUpdateCount: Long,
    val sourceCount: Long,
)

internal fun Map<String, String>.homeHistoryLimit(): Long =
    when {
        homeMode(HomeSection.History) != HomeMode.Hidden -> HOME_HISTORY_LIMIT
        homeMode(HomeSection.Continue) != HomeMode.Hidden -> 1L
        else -> 0L
    }

fun AppDatabase.loadHomeDashboardSnapshot(settings: AppSettings): HomeDashboardSnapshot {
    val modes = settings.homeSectionModes
    val historyLimit = modes.homeHistoryLimit()
    val localLimit = if (modes.homeMode(HomeSection.Local) == HomeMode.Hidden) 0L else HOME_LIBRARY_LIMIT
    val laterLimit = if (modes.homeMode(HomeSection.ReadLater) == HomeMode.Hidden) 0L else HOME_LIBRARY_LIMIT
    val recentHistories = if (historyLimit > 0) history.recentNow(historyLimit) else emptyList()
    val recentLocalComics = if (localLimit > 0) localComics.recentNow(localLimit) else emptyList()
    val recentReadLater = if (laterLimit > 0) readLater.recentNow(laterLimit) else emptyList()
    return HomeDashboardSnapshot(
        histories = recentHistories,
        historyCount = recentHistories.knownCountOrElse(historyLimit, history::countNow),
        localComics = recentLocalComics,
        localComicCount = recentLocalComics.knownCountOrElse(localLimit, localComics::countNow),
        readLater = recentReadLater,
        readLaterCount = recentReadLater.knownCountOrElse(laterLimit, readLater::countNow),
        imageFavoriteCount = imageFavorites.countNow(),
        followedUpdateCount = favorites.followedUpdateCountNow(settings),
        sourceCount = sources.countNow(),
    )
}

private inline fun List<*>.knownCountOrElse(
    limit: Long,
    count: () -> Long,
): Long = if (size < limit) size.toLong() else count()

const val HOME_HISTORY_LIMIT = 20L
const val HOME_LIBRARY_LIMIT = 12L
