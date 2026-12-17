package com.iread.feature.reader

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.iread.core.designsystem.token.IReadSheetShape
import kotlinx.coroutines.launch

@Composable
internal fun ReaderOverlayPanel(
    onDismiss: () -> Unit,
    panelColor: Color,
    shape: Shape = IReadSheetShape,
    content: @Composable ColumnScope.(dismiss: () -> Unit) -> Unit,
) {
    val progress = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    var closing by remember { mutableStateOf(false) }

    fun close() {
        if (closing) return
        closing = true
        scope.launch {
            progress.animateTo(0f, tween(durationMillis = EXIT_MS))
            onDismiss()
        }
    }

    LaunchedEffect(Unit) { progress.animateTo(1f, tween(durationMillis = ENTER_MS)) }

    Dialog(
        onDismissRequest = { close() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,

            dismissOnClickOutside = false,

            decorFitsSystemWindows = false,
        ),
    ) {

        val view = LocalView.current
        LaunchedEffect(Unit) {
            (view.parent as? DialogWindowProvider)?.window?.setDimAmount(0f)
        }
        Box(Modifier.fillMaxSize()) {

            Box(
                Modifier
                    .matchParentSize()
                    .background(Color.Black.copy(alpha = SCRIM_ALPHA * progress.value))
                    .pointerInput(Unit) { detectTapGestures { close() } },
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .graphicsLayer { translationY = (1f - progress.value) * size.height }
                    .clip(shape)
                    .background(panelColor)

                    .padding(bottom = navigationBarBottomInset())

                    .pointerInput(Unit) { detectTapGestures { } },
            ) {
                content { close() }
            }
        }
    }
}

private const val SCRIM_ALPHA = 0.32f

private const val ENTER_MS = 220
private const val EXIT_MS = 160

@Composable
private fun navigationBarBottomInset(): Dp {
    val density = LocalDensity.current
    val insetPx = WindowInsets.navigationBars.getBottom(density)
    if (insetPx > 0) return with(density) { insetPx.toDp() }
    val resources = LocalContext.current.resources
    val fallbackPx = remember(resources, density) {
        listOf("navigation_bar_gesture_height", "navigation_bar_height")
            .firstNotNullOfOrNull { name ->
                val id = resources.getIdentifier(name, "dimen", "android")
                if (id > 0) resources.getDimensionPixelSize(id) else null
            } ?: 0
    }
    return with(density) { fallbackPx.toDp() }
}
