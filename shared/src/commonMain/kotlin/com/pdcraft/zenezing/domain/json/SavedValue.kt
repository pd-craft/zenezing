package com.pdcraft.zenezing.domain.json

/** What an object of a read text holds for one value: [Missing] when it is left out or no use. */
sealed interface SavedValue<out T> {
    data object Missing : SavedValue<Nothing>

    data class Present<out T>(val value: T) : SavedValue<T>
}

/** The value, or [default] when it is missing. */
fun <T> SavedValue<T>.orDefault(default: T): T =
    when (this) {
        SavedValue.Missing -> default
        is SavedValue.Present -> value
    }

/** The value turned into another by [convert]; a missing one stays missing. */
inline fun <T, R> SavedValue<T>.map(convert: (T) -> R): SavedValue<R> =
    when (this) {
        SavedValue.Missing -> SavedValue.Missing
        is SavedValue.Present -> SavedValue.Present(convert(value))
    }
