package com.iread.core.designsystem.token

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object IReadType {
    val PageTitle = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 21.sp,
        fontWeight = FontWeight.Medium,

        letterSpacing = (-0.4).sp,

        lineHeight = 28.sp,
    )

    val CardTitle = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 16.sp,
        fontWeight = FontWeight.Medium,
        lineHeight = 22.sp,
    )

    val Body = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 14.sp,
        fontWeight = FontWeight.Normal,
    )

    val SettingLabel = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 15.sp,
        fontWeight = FontWeight.Normal,
        lineHeight = 22.sp,
    )

    val Caption = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 12.sp,
        fontWeight = FontWeight.Normal,

        lineHeight = 18.sp,
    )

    val MetricNumber = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontSize = 22.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = (-0.4).sp,
    )

    val ChapterHint = TextStyle(
        fontFamily = FontFamily.Serif,
        fontSize = 12.sp,
        fontWeight = FontWeight.Normal,
    )

}

internal val IReadTypography = Typography(
    titleLarge = IReadType.PageTitle,
    titleMedium = IReadType.CardTitle,

    titleSmall = IReadType.CardTitle,
    bodyLarge = IReadType.Body,
    bodyMedium = IReadType.Body,
    bodySmall = IReadType.Caption,
    labelSmall = IReadType.Caption,
)
