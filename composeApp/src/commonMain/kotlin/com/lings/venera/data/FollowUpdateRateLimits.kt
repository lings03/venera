package com.lings.venera.data

import com.lings.venera.core.AppJson
import com.lings.venera.core.AppLogger
import com.lings.venera.core.AppResult
import com.lings.venera.settings.ImplicitDataStore
import com.lings.venera.source.comicSourceHttpStatusCode
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** A source that answered HTTP 429 is skipped until [until]; [durationMillis] doubles on each repeat. */
@Serializable
internal data class SourceBackoff(
    val until: Long,
    val durationMillis: Long,
) {
    /** A backoff further in the future than the maximum came from a clock change and is ignored. */
    fun isActive(now: Long): Boolean = now < until && until - now <= MAX_RATE_LIMIT_BACKOFF_MILLIS
}

internal fun nextSourceBackoff(previous: SourceBackoff?, now: Long): SourceBackoff {
    val duration =
        previous
            ?.durationMillis
            ?.takeIf { it > 0L }
            ?.let { (it * 2).coerceAtMost(MAX_RATE_LIMIT_BACKOFF_MILLIS) }
            ?: INITIAL_RATE_LIMIT_BACKOFF_MILLIS
    return SourceBackoff(until = now + duration, durationMillis = duration)
}

internal fun AppResult.Failure.isRateLimitedFailure(): Boolean =
    throwable.comicSourceHttpStatusCode() == RATE_LIMITED_HTTP_STATUS || isRateLimitedFailureMessage(message)

internal fun isRateLimitedFailureMessage(message: String): Boolean {
    // Only the primary line: script stack locations below it may contain unrelated numbers.
    val primaryMessage =
        message
            .lineSequence()
            .firstOrNull()
            ?.trim()
            .orEmpty()
    return RATE_LIMITED_PATTERN.containsMatchIn(primaryMessage)
}

/** Per-source rate-limit backoff, persisted in implicit data so it survives restarts. */
internal class FollowUpdateRateLimits(
    private val implicitDataStore: ImplicitDataStore,
) {
    fun backoff(sourceKey: String): SourceBackoff? = read()[sourceKey]

    fun isBackingOff(sourceKey: String, now: Long): Boolean = backoff(sourceKey)?.isActive(now) == true

    suspend fun recordRateLimit(sourceKey: String, now: Long): SourceBackoff {
        val current = read()
        val next = nextSourceBackoff(current[sourceKey], now)
        write(current + (sourceKey to next))
        return next
    }

    suspend fun reset(sourceKey: String) {
        val current = read()
        if (sourceKey in current) write(current - sourceKey)
    }

    private fun read(): Map<String, SourceBackoff> {
        val encoded = (implicitDataStore.data.value[RATE_LIMITS_KEY] as? JsonPrimitive)?.contentOrNull
        if (encoded.isNullOrBlank()) return emptyMap()
        return runCatching { AppJson.decodeFromString(backoffMapSerializer, encoded) }
            .onFailure { AppLogger.warning("FollowUpdates", "Ignoring unreadable rate-limit state") }
            .getOrDefault(emptyMap())
    }

    /** A failed write only loses the backoff; it must not abort the remaining checks. */
    private suspend fun write(value: Map<String, SourceBackoff>) {
        try {
            implicitDataStore.put(
                RATE_LIMITS_KEY,
                if (value.isEmpty()) null else JsonPrimitive(AppJson.encodeToString(backoffMapSerializer, value)),
            )
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (throwable: Throwable) {
            AppLogger.warning("FollowUpdates", "Could not save rate-limit state", throwable)
        }
    }
}

internal const val INITIAL_RATE_LIMIT_BACKOFF_MILLIS = 15L * 60L * 1_000L
internal const val MAX_RATE_LIMIT_BACKOFF_MILLIS = 6L * 60L * 60L * 1_000L
private const val RATE_LIMITED_HTTP_STATUS = 429
private const val RATE_LIMITS_KEY = "follow_updates_rate_limits"
private val RATE_LIMITED_PATTERN = Regex("""(?i)\b429\b|too\s+many\s+requests""")
private val backoffMapSerializer = MapSerializer(String.serializer(), SourceBackoff.serializer())
