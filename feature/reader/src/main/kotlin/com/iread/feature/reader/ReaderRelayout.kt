package com.iread.feature.reader

import com.iread.core.model.ReaderStyle

internal enum class Repaginate {

    NONE,

    GEOMETRY,

    GLYPH,
}

/** 判断排版变化后是否需要重新分页。 */
internal object ReaderRelayout {

    fun of(old: ReaderStyle, new: ReaderStyle): Repaginate = when {
        glyphChanged(old, new) -> Repaginate.GLYPH
        geometryChanged(old, new) -> Repaginate.GEOMETRY
        else -> Repaginate.NONE
    }

    fun geometryChanged(old: ReaderStyle, new: ReaderStyle): Boolean =
        new.fontSizeSp != old.fontSizeSp ||
            new.lineHeightMultiplier != old.lineHeightMultiplier ||
            new.firstLineIndentEm != old.firstLineIndentEm ||
            new.paddingLeftDp != old.paddingLeftDp ||
            new.paddingRightDp != old.paddingRightDp ||
            new.paddingTopDp != old.paddingTopDp ||
            new.paddingBottomDp != old.paddingBottomDp ||

            new.layoutMode != old.layoutMode

    fun glyphChanged(old: ReaderStyle, new: ReaderStyle): Boolean =
        new.font != old.font ||
            new.fontWeight != old.fontWeight ||
            new.letterSpacingEm != old.letterSpacingEm ||
            new.fontId != old.fontId
}
