package com.iread.feature.bookshelf

internal enum class ShelfBackTarget {

    EXIT_SELECTION,

    EXIT_SEARCH,

    EXIT_GROUP,

    PAGE,
}

internal object ShelfInteractionRules {

    fun backTarget(state: ShelfUiState): ShelfBackTarget = when {
        state.selectionMode -> ShelfBackTarget.EXIT_SELECTION
        state.searchVisible -> ShelfBackTarget.EXIT_SEARCH
        state.groupFilter != null -> ShelfBackTarget.EXIT_GROUP
        else -> ShelfBackTarget.PAGE
    }
}
