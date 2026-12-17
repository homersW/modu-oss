package com.iread.feature.reader

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.Canvas
import com.iread.core.designsystem.token.IReadSpacing
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.background
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.width
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.iread.core.model.PageTurnMode
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.iread.core.designsystem.token.IReadColor
import com.iread.core.designsystem.token.ReaderBehavior
import com.iread.core.designsystem.token.ReaderPalette
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlin.math.abs

private data class TurnAnimation(
    val direction: Int,
    val outgoing: ReaderFrame,
    val incoming: ReaderFrame,

    val outgoingRight: ReaderFrame? = null,
    val incomingRight: ReaderFrame? = null,
)

@Composable
fun ReaderPager(
    state: ReaderViewModel.UiState,
    palette: ReaderPalette,
    metrics: ReaderMetrics,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onCenterTap: () -> Unit,
    onUserInteraction: () -> Unit,
    onCurlSlow: () -> Unit,
    modifier: Modifier = Modifier,

    leftHandMode: Boolean = false,

    pullDownBookmarkEnabled: Boolean = false,

    onPullDownBookmark: () -> Unit = {},

    selectionActive: Boolean = false,

    onLongPressAt: (chapterIndex: Int, offset: Int) -> Unit = { _, _ -> },

    onNoteBubbleClick: ((IntRange) -> Unit)? = null,
    onClearSelection: () -> Unit = {},

    onImageTap: (String) -> Unit = {},
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    val hitPaint = remember(state.style.font, metrics.fontSizePx, density.density, density.fontScale) {
        ReaderPaint.create(state.style, density.density, density.fontScale, 0xFF000000.toInt())
    }

    val noteBubbles = remember(
        state.frame?.key,
        state.notes,
        state.style,
        metrics,
        density.density,
        density.fontScale,
    ) {
        val frame = state.frame
        if (frame == null) {
            emptyList()
        } else {
            noteBubbleLayout(
                frame = frame,
                style = state.style,
                metrics = metrics,
                marks = state.notes.marksFor(frame),
                density = density.density,
                fontScale = density.fontScale,
            )
        }
    }

    var progress by remember { mutableFloatStateOf(0f) }
    var animation by remember { mutableStateOf<TurnAnimation?>(null) }
    var animJob by remember { mutableStateOf<Job?>(null) }

    var dragPx by remember { mutableFloatStateOf(0f) }

    val dragSamples = remember { ArrayDeque<Pair<Long, Float>>() }

    var dragStartY by remember { mutableFloatStateOf(0f) }
    var dragStartX by remember { mutableFloatStateOf(0f) }
    var dragVerticalPx by remember { mutableFloatStateOf(0f) }
    var dragBlocked by remember { mutableStateOf(false) }
    var dragDirection by remember { mutableIntStateOf(0) }

    var dragIgnored by remember { mutableStateOf(false) }

    var pullProgress by remember { mutableFloatStateOf(0f) }

    val spreadActive = state.spread

    val commitDistancePx = with(density) { ReaderBehavior.SWIPE_MIN_DISTANCE_DP.dp.toPx() }

    val flingThresholdPx = with(density) {
        ReaderBehavior.SWIPE_FLING_VELOCITY_DP_PER_SEC.dp.toPx()
    }

    fun playToEnd(mode: PageTurnMode) {
        animJob?.cancel()
        animJob = scope.launch {
            val from = progress
            val modeNow = mode

            val isBookTurn = spreadActive && modeNow == PageTurnMode.CURL
            val spec: androidx.compose.animation.core.AnimationSpec<Float> = if (isBookTurn) {
                tween<Float>(BOOK_TURN_MS, easing = androidx.compose.animation.core.FastOutSlowInEasing)
            } else {
                tween<Float>(ReaderBehavior.PAGE_ANIMATION_MS)
            }
            coroutineScope {
                if (modeNow == PageTurnMode.CURL) {

                    launch {
                        watchCurlFrameRate(isActive = { progress < 0.999f }, onSlow = onCurlSlow)
                    }
                }
                animate(from, 1f, animationSpec = spec) { value, _ ->
                    progress = value
                }
            }
        }
    }

    fun bounceBack() {
        animJob?.cancel()
        animJob = scope.launch {
            val from = progress
            animate(from, 0f, animationSpec = tween(BOUNCE_BACK_MS)) { value, _ ->
                progress = value
            }
            if (progress <= 0.001f) animation = null
        }
    }

    fun requestTurn(direction: Int) {
        val spreadOn = state.rightFrame != null
        val outgoing = state.frame

        val incoming = if (direction > 0) {
            if (spreadOn) state.spreadNextLeft ?: state.nextFrame else state.nextFrame
        } else {
            if (spreadOn) state.spreadPrevLeft ?: state.previousFrame else state.previousFrame
        }
        if (outgoing == null || incoming == null) {

            if (direction > 0) onNext() else onPrevious()
            return
        }
        progress = 0f
        animation = TurnAnimation(
            direction = direction,
            outgoing = outgoing,
            incoming = incoming,
            outgoingRight = if (spreadOn) state.rightFrame else null,
            incomingRight = if (!spreadOn) {
                null
            } else if (direction > 0) {
                state.spreadNextRight
            } else {
                state.spreadPrevRight
            },
        )

        playToEnd(state.effectiveTurnMode)
        if (direction > 0) onNext() else onPrevious()
    }

    LaunchedEffect(animation, state.frame?.key, progress) {
        val current = animation ?: return@LaunchedEffect
        if (state.frame?.key == current.incoming.key && progress >= 1f) animation = null
    }

    Box(
        modifier = modifier
            .fillMaxSize()

            .pointerInput(
                pullDownBookmarkEnabled,
                state.effectiveTurnMode,
                selectionActive,
                onPullDownBookmark,
            ) {
                if (!pullDownBookmarkEnabled || !state.effectiveTurnMode.isHorizontal || selectionActive) {
                    return@pointerInput
                }
                val zonePx = ReaderBehavior.PULL_DOWN_ZONE_DP.dp.toPx()
                val triggerPx = ReaderBehavior.PULL_DOWN_TRIGGER_DP.dp.toPx()
                var startY = 0f
                var pulled = 0f
                detectVerticalDragGestures(
                    onDragStart = { offset ->
                        startY = offset.y
                        pulled = 0f
                        pullProgress = 0f
                    },
                    onDragCancel = {
                        pulled = 0f
                        pullProgress = 0f
                    },
                    onDragEnd = {
                        if (pulled >= triggerPx && startY <= zonePx) onPullDownBookmark()
                        pulled = 0f
                        pullProgress = 0f
                    },
                    onVerticalDrag = { change, dragAmount ->
                        if (startY > zonePx) return@detectVerticalDragGestures

                        pulled = (pulled + dragAmount).coerceAtLeast(0f)
                        pullProgress = (pulled / triggerPx).coerceIn(0f, 1f)
                        if (pulled > 0f) change.consume()
                    },
                )
            }

            .pointerInput(
                state.frame?.key,
                state.rightFrame?.key,
                metrics,
                state.effectiveTurnMode,
                selectionActive,
                leftHandMode,
                noteBubbles,
            ) {
                detectTapGestures(
                    onLongPress = { offset ->
                        if (selectionActive) return@detectTapGestures
                        val frame = state.frame ?: return@detectTapGestures

                        val right = state.rightFrame
                        if (right != null) {
                            val gutterPx = with(density) { SPREAD_GUTTER.toPx() }
                            val rightStart = (size.width + gutterPx) / 2f
                            if (offset.x >= rightStart) {
                                onLongPressAt(
                                    right.chapterIndex,
                                    right.offsetAt(
                                        hitPaint,
                                        metrics,
                                        state.style,
                                        offset.x - rightStart,
                                        offset.y,
                                    ),
                                )
                                return@detectTapGestures
                            }
                        }
                        onLongPressAt(
                            frame.chapterIndex,
                            frame.offsetAt(hitPaint, metrics, state.style, offset.x, offset.y),
                        )
                    },
                    onTap = { offset ->

                        if (selectionActive) {
                            onClearSelection()
                            return@detectTapGestures
                        }

                        val bubbleRange = noteBubbles.rangeAt(offset.x, offset.y, density.density)
                        if (bubbleRange != null && onNoteBubbleClick != null) {
                            onUserInteraction()
                            onNoteBubbleClick(bubbleRange)
                            return@detectTapGestures
                        }

                        state.frame?.imageKeyAt(metrics, offset.x, offset.y)?.let { key ->
                            onUserInteraction()
                            onImageTap(key)
                            return@detectTapGestures
                        }
                        onUserInteraction()
                        val horizontal = state.effectiveTurnMode.isHorizontal
                        val buffer = ReaderBehavior.TAP_ZONE_BUFFER_DP.dp.toPx()

                        val leftTurn = if (leftHandMode) 1 else -1
                        val rightTurn = if (leftHandMode) -1 else 1

                        val hitLeft = offset.x <= buffer || offset.x < size.width / 3f
                        val hitRight = offset.x >= size.width - buffer || offset.x > size.width * 2f / 3f
                        when {
                            !horizontal -> onCenterTap()
                            hitLeft -> requestTurn(leftTurn)
                            hitRight -> requestTurn(rightTurn)
                            else -> onCenterTap()
                        }
                    },
                )
            }

            .pointerInput(
                state.frame?.key,
                state.rightFrame?.key,
                metrics,
                state.effectiveTurnMode,
                selectionActive,
            ) {
                if (!state.effectiveTurnMode.isHorizontal) return@pointerInput
                val containerWidth = size.width.toFloat().coerceAtLeast(1f)
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        dragPx = 0f
                        dragSamples.clear()
                        dragStartY = offset.y
                        dragStartX = offset.x
                        dragVerticalPx = 0f
                        dragBlocked = false
                        dragDirection = 0

                        dragIgnored = selectionActive
                        if (!dragIgnored) onUserInteraction()
                    },
                    onHorizontalDrag = drag@{ change, amount ->
                        if (dragIgnored) return@drag
                        dragPx += amount

                        if (dragPx > 0f && dragStartX < containerWidth * BACK_GUARD_WIDTH_RATIO) {

                            dragIgnored = true
                            dragPx = 0f
                            bounceBack()
                            return@drag
                        }
                        val sampleNow = System.currentTimeMillis()
                        dragSamples.addLast(sampleNow to dragPx)
                        while (dragSamples.isNotEmpty() && sampleNow - dragSamples.first().first > FLING_WINDOW_MS) {
                            dragSamples.removeFirst()
                        }

                        dragVerticalPx = maxOf(dragVerticalPx, abs(change.position.y - dragStartY))
                        val direction = if (dragPx < 0) 1 else -1
                        dragDirection = direction
                        val spreadOn = state.rightFrame != null
                        val outgoing = state.frame ?: return@drag
                        val incoming = if (direction > 0) {
                            if (spreadOn) state.spreadNextLeft ?: state.nextFrame else state.nextFrame
                        } else {
                            if (spreadOn) state.spreadPrevLeft ?: state.previousFrame else state.previousFrame
                        }
                        if (incoming == null) {

                            dragBlocked = true
                            return@drag
                        }
                        if (animation?.incoming?.key != incoming.key) {
                            animation = TurnAnimation(
                                direction = direction,
                                outgoing = outgoing,
                                incoming = incoming,
                                outgoingRight = if (spreadOn) state.rightFrame else null,
                                incomingRight = if (!spreadOn) {
                                    null
                                } else if (direction > 0) {
                                    state.spreadNextRight
                                } else {
                                    state.spreadPrevRight
                                },
                            )
                        }
                        progress = (abs(dragPx) / containerWidth).coerceIn(0f, 1f)
                    },
                    onDragEnd = {
                        if (dragIgnored) {
                            dragIgnored = false
                            dragPx = 0f
                        } else {
                            val current = animation
                            val ratio = progress

                            val velocity = dragSamples.lastOrNull()?.let { last ->
                                dragSamples.firstOrNull()?.let { first ->
                                    val dt = (last.first - first.first).coerceAtLeast(1L)
                                    (last.second - first.second) / dt * 1000f
                                }
                            } ?: 0f
                            val committed = !dragBlocked && current != null && isPageTurnCommit(
                                horizontalPx = dragPx,
                                verticalPx = dragVerticalPx,
                                distanceThresholdPx = if (spreadActive) {
                                    maxOf(commitDistancePx, containerWidth * SPREAD_COMMIT_WIDTH_RATIO)
                                } else {
                                    commitDistancePx
                                },
                                progressRatio = ratio,
                                velocityPxPerSec = velocity,
                                flingVelocityThresholdPx = flingThresholdPx,
                            )
                            if (dragBlocked) {

                                if (dragDirection > 0) onNext() else onPrevious()
                            } else if (committed) {
                                playToEnd(state.effectiveTurnMode)
                                if (current.direction > 0) onNext() else onPrevious()
                            } else {

                                dragBlocked = false
                                bounceBack()
                            }
                            dragPx = 0f
                        }
                    },
                    onDragCancel = {
                        dragBlocked = false
                        dragIgnored = false
                        dragPx = 0f
                        bounceBack()
                    },
                )
            },
    ) {

        val current = animation
        val resting = state.frame
        val paper = palette.background

        if (pullDownBookmarkEnabled && pullProgress > 0.02f) {
            val p = pullProgress
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = IReadSpacing.xxs)
                    .size(26.dp, (10 + 30 * p).dp)
                    .clip(
                        androidx.compose.foundation.shape.RoundedCornerShape(
                            bottomStart = 13.dp,
                            bottomEnd = 13.dp,
                        ),
                    )
                    .background(IReadColor.Brand.copy(alpha = 0.30f + 0.55f * p)),
            )
        }
        if (current == null) {
            if (resting != null) {
                ReaderFace(
                    left = resting,
                    right = state.rightFrame,
                    state = state,
                    metrics = metrics,
                    palette = palette,
                    paper = paper,
                    modifier = Modifier.fillMaxSize(),

                    singleOnRight = state.spread,
                )
            }
        } else if (state.spread && state.effectiveTurnMode == PageTurnMode.CURL &&
            (current.outgoingRight != null || current.incomingRight != null)
        ) {

            SpreadFlipTurn(
                current = current,
                progress = progress.coerceIn(0f, 1f),
                state = state,
                metrics = metrics,
                palette = palette,
                paper = paper,
            )
        } else {
            val p = progress.coerceIn(0f, 1f)
            when (state.effectiveTurnMode) {
                PageTurnMode.SLIDE -> {

                    ReaderFace(
                        left = current.outgoing,
                        right = current.outgoingRight,
                        state = state,
                        metrics = metrics,
                        palette = palette,
                        paper = paper,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { translationX = -current.direction * size.width * p },
                    )
                    ReaderFace(
                        left = current.incoming,
                        right = current.incomingRight,
                        state = state,
                        metrics = metrics,
                        palette = palette,
                        paper = paper,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { translationX = current.direction * size.width * (1f - p) },
                    )
                }

                PageTurnMode.COVER, PageTurnMode.SCROLL -> {

                    if (current.direction > 0) {
                        ReaderFace(
                            left = current.outgoing,
                            right = current.outgoingRight,
                            state = state,
                            metrics = metrics,
                            palette = palette,
                            paper = paper,
                            modifier = Modifier.fillMaxSize(),
                        )
                        ReaderFace(
                            left = current.incoming,
                            right = current.incomingRight,
                            state = state,
                            metrics = metrics,
                            palette = palette,
                            paper = paper,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer { translationX = size.width * (1f - p) },
                        )
                    } else {

                        ReaderFace(
                            left = current.incoming,
                            right = current.incomingRight,
                            state = state,
                            metrics = metrics,
                            palette = palette,
                            paper = paper,
                            modifier = Modifier.fillMaxSize(),
                        )
                        ReaderFace(
                            left = current.outgoing,
                            right = current.outgoingRight,
                            state = state,
                            metrics = metrics,
                            palette = palette,
                            paper = paper,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer { translationX = size.width * p },
                        )
                    }
                }

                PageTurnMode.CURL -> {
                    val shadowWidth = with(density) { CURL_SHADOW_DP.dp.toPx() }

                    val shadowColor = IReadColor.TextPrimary.copy(alpha = CURL_SHADOW_ALPHA)

                    val fromLeft = current.direction < 0
                    ReaderFace(
                        left = current.incoming,
                        right = current.incomingRight,
                        state = state,
                        metrics = metrics,
                        palette = palette,
                        paper = paper,
                        modifier = Modifier.fillMaxSize(),
                    )
                    ReaderFace(
                        left = current.outgoing,
                        right = current.outgoingRight,
                        state = state,
                        metrics = metrics,
                        palette = palette,
                        paper = paper,
                        modifier = Modifier
                            .fillMaxSize()
                            .curlClip(
                                progress = p,
                                shadowWidth = shadowWidth,
                                fromLeft = fromLeft,
                                shadowColor = shadowColor,
                            ),
                    )
                }
            }
        }
    }
}

private fun Modifier.curlClip(
    progress: Float,
    shadowWidth: Float,
    fromLeft: Boolean,
    shadowColor: Color,
): Modifier = drawWithContent {
    if (fromLeft) {
        val folded = (size.width * progress).coerceIn(0f, size.width)
        clipRect(left = folded) { this@drawWithContent.drawContent() }
        if (folded > 0f && folded < size.width) {
            val right = (folded + shadowWidth).coerceAtMost(size.width)
            drawRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(shadowColor, Color.Transparent),
                    startX = folded,
                    endX = right,
                ),
                topLeft = Offset(folded, 0f),
                size = Size((right - folded).coerceAtLeast(1f), size.height),
            )
        }
    } else {
        val visible = (size.width * (1f - progress)).coerceIn(0f, size.width)
        clipRect(right = visible) { this@drawWithContent.drawContent() }
        if (visible > 0f && visible < size.width) {
            val left = (visible - shadowWidth).coerceAtLeast(0f)
            drawRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(Color.Transparent, shadowColor),
                    startX = left,
                    endX = visible,
                ),
                topLeft = Offset(left, 0f),
                size = Size((visible - left).coerceAtLeast(1f), size.height),
            )
        }
    }
}

private const val CURL_SHADOW_ALPHA = 0.18f
private const val CURL_SHADOW_DP = 18f

private const val BACK_GUARD_WIDTH_RATIO = 0.08f

private const val COMMIT_RATIO = 0.25f
private const val BOUNCE_BACK_MS = 200

internal fun isPageTurnCommit(
    horizontalPx: Float,
    verticalPx: Float,
    distanceThresholdPx: Float,
    progressRatio: Float,

    velocityPxPerSec: Float = 0f,

    flingVelocityThresholdPx: Float = Float.MAX_VALUE,
): Boolean {
    val horizontal = abs(horizontalPx)

    val fling = abs(velocityPxPerSec) >= flingVelocityThresholdPx &&
        velocityPxPerSec * horizontalPx > 0f &&
        horizontal >= distanceThresholdPx * FLING_MIN_DISTANCE_RATIO
    val farEnough = horizontal >= distanceThresholdPx ||
        progressRatio >= COMMIT_RATIO ||
        fling
    if (!farEnough) return false
    return horizontal >= abs(verticalPx) * ReaderBehavior.SWIPE_HORIZONTAL_RATIO
}

private const val FLING_MIN_DISTANCE_RATIO = 0.6f

private const val FLING_WINDOW_MS = 120L

private suspend fun watchCurlFrameRate(isActive: () -> Boolean, onSlow: () -> Unit) {
    var slowFrames = 0
    var previous: Long? = null
    while (isActive()) {
        val now = withFrameNanos { it }
        val last = previous
        previous = now
        if (last == null) continue
        slowFrames = if (now - last > SLOW_FRAME_BUDGET_NS) slowFrames + 1 else 0
        if (slowFrames >= SLOW_FRAME_LIMIT) {
            onSlow()
            return
        }
    }
}

private const val SLOW_FRAME_BUDGET_NS = 33_000_000L

private const val SLOW_FRAME_LIMIT = 8

@Composable
private fun ReaderFace(
    left: ReaderFrame,
    right: ReaderFrame?,
    state: ReaderViewModel.UiState,
    metrics: ReaderMetrics,
    palette: ReaderPalette,
    paper: Color,
    modifier: Modifier = Modifier,

    singleOnRight: Boolean = false,
) {
    if (right == null) {
        if (singleOnRight) {
            Row(modifier = modifier, horizontalArrangement = Arrangement.spacedBy(SPREAD_GUTTER)) {
                Spacer(Modifier.weight(1f))
                ReaderPage(
                    frame = left,
                    state = state,
                    metrics = metrics,
                    palette = palette,
                    paper = paper,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
            }
        } else {
            ReaderPage(
                frame = left,
                state = state,
                metrics = metrics,
                palette = palette,
                paper = paper,
                modifier = modifier,
            )
        }
    } else {
        Row(
            modifier = modifier,
            horizontalArrangement = Arrangement.spacedBy(SPREAD_GUTTER),
        ) {
            ReaderPage(
                frame = left,
                state = state,
                metrics = metrics,
                palette = palette,
                paper = paper,
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
            ReaderPage(
                frame = right,
                state = state,
                metrics = metrics,
                palette = palette,
                paper = paper,
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
        }
    }
}

@Composable
private fun ReaderPage(
    frame: ReaderFrame,
    state: ReaderViewModel.UiState,
    metrics: ReaderMetrics,
    palette: ReaderPalette,
    paper: Color,
    modifier: Modifier = Modifier,
) {

    val highlights = remember(frame, state.highlight) { state.highlight.rangesFor(frame) }
    val noteMarks = remember(frame, state.notes) { state.notes.marksFor(frame) }
    ReaderPageCanvas(
        frame = frame,
        style = state.style,
        metrics = metrics,
        textColor = palette.text,
        backgroundColor = paper,
        highlights = highlights,
        noteMarks = noteMarks,
        modifier = modifier,
    )
}

private val SPREAD_GUTTER = 0.dp

private const val BOOK_TURN_SHADE_ALPHA = 0.35f

private const val BOOK_TURN_MS = 600

private const val SPREAD_COMMIT_WIDTH_RATIO = 0.18f

@Composable
private fun SpreadFlipTurn(
    current: TurnAnimation,
    progress: Float,
    state: ReaderViewModel.UiState,
    metrics: ReaderMetrics,
    palette: ReaderPalette,
    paper: Color,
) {
    val forward = current.direction >= 0

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val pageW = constraints.maxWidth / 2f
        val halfWidth = with(LocalDensity.current) { pageW.toDp() }

        val pose = FlipPoseMath.of(progress = progress, forward = forward, pageWidthPx = pageW)
        val theta = pose.thetaDeg
        val showingFront = pose.showingFront

        val front = if (forward) current.outgoingRight else current.outgoing
        val back = if (forward) current.incoming else current.incomingRight

        val shade = pose.shade
        val projected = pose.projected

        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(SPREAD_GUTTER),
        ) {
            Box(Modifier.weight(1f).fillMaxHeight()) {
                ReaderPage(
                    frame = if (forward) current.outgoing else current.incoming,
                    state = state,
                    metrics = metrics,
                    palette = palette,
                    paper = paper,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Box(Modifier.weight(1f).fillMaxHeight()) {
                ReaderPage(
                    frame = if (forward) {
                        current.incomingRight ?: current.outgoing
                    } else {
                        current.outgoingRight ?: current.outgoing
                    },
                    state = state,
                    metrics = metrics,
                    palette = palette,
                    paper = paper,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }

        if (projected > 0.001f) {
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .width(halfWidth * 2f)
                    .fillMaxHeight()
                    .drawBehind {
                        val spine = size.width / 2f
                        val band = size.width * 0.08f
                        drawRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color.Black.copy(alpha = projected),
                                    Color.Transparent,
                                ),
                                startX = spine - band,
                                endX = spine + band,
                            ),
                        )
                    },
            )
        }

        val frame = if (showingFront) front else back
        if (frame != null) {
            Box(
                modifier = Modifier
                    .align(
                        when (pose.slot) {
                            PaperSlot.START -> Alignment.CenterStart
                            PaperSlot.END -> Alignment.CenterEnd
                        },
                    )
                    .width(halfWidth)
                    .fillMaxHeight()
                    .graphicsLayer {

                        transformOrigin = TransformOrigin(if (pose.spineOnLeft) 0f else 1f, 0.5f)
                        rotationY = pose.rotationYDeg
                        cameraDistance = pose.cameraDistancePx

                        shape = androidx.compose.ui.graphics.RectangleShape
                        clip = false
                        this.shadowElevation = FLIP_LIFT_SHADOW_DP * pose.lift * density
                        ambientShadowColor = Color.Black.copy(alpha = 0.22f)
                        spotShadowColor = Color.Black.copy(alpha = 0.26f)
                    }
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(FLIP_CORNER_DP))
                    .flipShade(shade, spineOnLeft = pose.spineOnLeft),
            ) {
                ReaderPage(
                    frame = frame,
                    state = state,
                    metrics = metrics,
                    palette = palette,
                    paper = paper,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

private fun Modifier.flipShade(alpha: Float, spineOnLeft: Boolean): Modifier = drawWithContent {
    this@drawWithContent.drawContent()

    if (alpha > 0.001f) {
        drawRect(color = Color.Black.copy(alpha = alpha))

        val band = size.width * 0.35f
        drawRect(
            brush = Brush.horizontalGradient(
                colors = listOf(Color.Black.copy(alpha = alpha * 0.45f), Color.Transparent),
                startX = if (spineOnLeft) 0f else size.width,
                endX = if (spineOnLeft) band else size.width - band,
            ),
        )
    }

    val edgePx = FLIP_EDGE_PX.toPx()
    drawRect(
        color = Color.Black.copy(alpha = (0.30f + alpha * 0.40f).coerceAtMost(0.75f)),
        topLeft = Offset(
            x = if (spineOnLeft) size.width - edgePx else 0f,
            y = 0f,
        ),
        size = Size(edgePx, size.height),
    )
}

private const val FLIP_LIFT_SHADOW_DP = 10f

private val FLIP_CORNER_DP = 2.dp

private val FLIP_EDGE_PX = 1.5.dp
