package com.iread.core.designsystem.token

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

internal val IReadShapes = Shapes(

    extraSmall = RoundedCornerShape(10.dp),

    small = RoundedCornerShape(IReadRadius.sm),

    medium = RoundedCornerShape(IReadRadius.md),
    large = RoundedCornerShape(IReadRadius.lg),

    extraLarge = RoundedCornerShape(IReadRadius.sheet),
)

val IReadSheetShape = RoundedCornerShape(
    topStart = IReadRadius.sheet,
    topEnd = IReadRadius.sheet,
)
