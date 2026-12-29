package com.lings.venera.core

/** Preserve the original failure if cleanup also fails. */
internal inline fun Throwable.runCleanup(block: () -> Unit) {
    runCatching(block).onFailure(::addSuppressed)
}

sealed interface AppResult<out T> {
    data class Success<T>(
        val value: T,
        val next: String? = null,
        val maxPage: Int? = null,
    ) : AppResult<T>

    data class Failure(
        val message: String,
        val throwable: Throwable? = null,
    ) : AppResult<Nothing>
}

suspend inline fun <T> suspendAppResultOf(crossinline block: suspend () -> T): AppResult<T> =
    try {
        AppResult.Success(block())
    } catch (throwable: Throwable) {
        AppResult.Failure(
            message = throwable.message ?: throwable::class.simpleName.orEmpty(),
            throwable = throwable,
        )
    }

fun <T> AppResult<T>.getOrNull(): T? = (this as? AppResult.Success)?.value
