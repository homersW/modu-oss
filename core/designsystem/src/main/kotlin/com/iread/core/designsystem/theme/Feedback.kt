package com.iread.core.designsystem.theme

import androidx.compose.material.ripple.RippleAlpha
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.material3.RippleConfiguration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import com.iread.core.designsystem.token.IReadColor

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IReadSettingsFeedback(content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalRippleConfiguration provides RippleConfiguration(
            color = IReadColor.Brand,
            rippleAlpha = RippleAlpha(
                pressedAlpha = 0.08f,
                focusedAlpha = 0.06f,
                draggedAlpha = 0.08f,
                hoveredAlpha = 0.04f,
            ),
        ),
        content = content,
    )
}
