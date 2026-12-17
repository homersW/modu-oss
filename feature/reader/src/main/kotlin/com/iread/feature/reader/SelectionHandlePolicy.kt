package com.iread.feature.reader

internal data class HandleLayers(
    val startOnLeft: Boolean,
    val startOnRight: Boolean,
    val endOnLeft: Boolean,
    val endOnRight: Boolean,
) {

    val barOnLeft: Boolean get() = endOnLeft
    val barOnRight: Boolean get() = endOnRight
}

internal fun handleLayers(
    leftVisible: Boolean,
    rightVisible: Boolean,
    leftHoldsStart: Boolean,
    leftHoldsEnd: Boolean,
    rightHoldsStart: Boolean,
    rightHoldsEnd: Boolean,
): HandleLayers {

    val startOnLeft = leftVisible && (leftHoldsStart || !rightHoldsStart)
    val startOnRight = rightVisible && rightHoldsStart

    val endOnRight = rightVisible && (rightHoldsEnd || !leftHoldsEnd)

    val endOnLeft = leftVisible && (leftHoldsEnd || !rightVisible)

    return HandleLayers(
        startOnLeft = startOnLeft,
        startOnRight = startOnRight,
        endOnLeft = endOnLeft,
        endOnRight = endOnRight,
    )
}

internal data class FrameSelectionFit(

    val covers: Boolean,

    val holdsStart: Boolean,

    val holdsEnd: Boolean,
)

internal fun fitSelectionToFrame(
    chapterStart: Int,
    frameStartChar: Int,
    frameEndChar: Int,
    selectionStart: Int,
    selectionEnd: Int,
): FrameSelectionFit {
    val absoluteStart = chapterStart + selectionStart
    val absoluteEnd = chapterStart + selectionEnd
    return FrameSelectionFit(
        covers = absoluteStart <= frameEndChar && absoluteEnd >= frameStartChar,
        holdsStart = absoluteStart in frameStartChar..frameEndChar,
        holdsEnd = absoluteEnd in frameStartChar..frameEndChar,
    )
}
