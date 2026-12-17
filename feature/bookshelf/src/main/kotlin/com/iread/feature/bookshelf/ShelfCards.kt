package com.iread.feature.bookshelf

import androidx.compose.ui.semantics.Role
import com.iread.core.designsystem.component.GlyphFolder
import com.iread.core.designsystem.component.GlyphChevronRight
import androidx.compose.ui.graphics.luminance
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.iread.core.designsystem.token.IReadColor
import com.iread.core.designsystem.token.IReadRadius
import com.iread.core.designsystem.token.IReadSize
import com.iread.core.designsystem.token.IReadSpacing
import com.iread.core.designsystem.token.IReadType
import com.iread.core.designsystem.token.IReadIconSize
import com.iread.core.model.Book
import com.iread.core.model.BookFormat
import com.iread.core.model.Group
import com.iread.core.model.ReadState
import com.iread.core.model.SourceState

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun BookGridCard(
    book: Book,
    selected: Boolean,
    selectionMode: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()

            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,

                onLongClickLabel = "长按管理这本书",
                role = Role.Button,
            ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()

                .aspectRatio(2f / 2.75f)

                .coverClipNoLayer(),
        ) {
            CoverPlaceholder(
                book = book,
                modifier = Modifier
                    .fillMaxSize()

                    .then(
                        if (book.sourceState == SourceState.OK) Modifier
                        else Modifier.alpha(0.55f),
                    ),

                clipSelf = false,

                elevation = 0.dp,

            )

            if (book.sourceState != SourceState.OK) {
                StateBadge("源文件失效", Modifier.align(Alignment.Center))
            }

            if (book.pinned) {
                StateBadge("置顶", Modifier.align(Alignment.TopStart), container = IReadColor.Brand.copy(alpha = 0.92f), contentColor = Color.White)
            }

            val badge: String? = when {

                book.readState == ReadState.FINISHED -> "已读"
                book.progressPercent > 0 -> "${book.progressPercent}%"
                else -> null
            }
            if (badge != null) {
                Box(

                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(IReadSpacing.xs)
                        .clip(RoundedCornerShape(IReadRadius.sm))

                        .background(Color(0xF2FFFEFA))
                        .heightIn(min = 22.dp)
                        .widthIn(min = 34.dp)
                        .padding(horizontal = 6.dp, vertical = 1.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = badge,
                        color = Color(0xFF303036),

                        style = IReadType.Caption,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }

            if (selectionMode) SelectionOverlay(selected)
        }

        ShelfCardTitle(text = book.title)
    }
}

@Composable
private fun ShelfCardTitle(
    text: String,
    modifier: Modifier = Modifier,
    trailing: String? = null,
) {
    Text(
        text = buildAnnotatedString {
            append(text)
            if (trailing != null) {
                withStyle(SpanStyle(color = IReadColor.TextSecondary, fontSize = 12.sp)) {

                    append(" · ")
                    append(trailing)
                }
            }
        },

        style = IReadType.Caption.copy(
            fontSize = 14.sp,
            lineHeight = 18.sp,
            fontWeight = FontWeight.Medium,
        ),
        color = IReadColor.TextPrimary,
        minLines = 2,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.padding(top = IReadSpacing.xs),
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun GroupGridCard(
    group: Group,
    covers: List<Book>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,

    onLongClick: (() -> Unit)? = null,
) {

    Column(
        modifier = modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,

                onLongClickLabel = "长按管理这个分组",
                role = Role.Button,
            ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()

                .aspectRatio(2f / 2.75f)
                .shadow(elevation = 3.dp, shape = CoverShape, clip = false)
                .clip(CoverShape)
                .background(IReadColor.ContentCard),
        ) {
            if (covers.isEmpty()) {

                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    GlyphFolder(
                        tint = IReadColor.TextSecondary.copy(alpha = 0.6f),
                        modifier = Modifier.size(IReadIconSize.xl),
                    )
                }
            } else {
                CoverMosaic(covers.take(4))
            }

            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 5.dp, bottom = 5.dp)
                    .background(
                        color = Color.Black.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(IReadRadius.xs),
                    )
                    .padding(horizontal = 5.dp, vertical = 1.dp),
            ) {
                Text(
                    text = "${group.memberCount} 本",
                    color = Color.White,

                    style = IReadType.Caption.copy(fontSize = 10.sp, lineHeight = 13.sp),
                    maxLines = 1,
                )
            }
        }

        ShelfCardTitle(text = group.name)
    }
}

private val MOSAIC_GAP = 1.5.dp

@Composable
private fun CoverMosaic(covers: List<Book>) {
    when (covers.size) {
        0 -> Unit
        1 -> CoverSlot(covers[0], Modifier.fillMaxSize())
        2 -> Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(MOSAIC_GAP)) {
            CoverSlot(covers[0], Modifier.weight(1f).fillMaxHeight())
            CoverSlot(covers[1], Modifier.weight(1f).fillMaxHeight())
        }
        else -> Column(
            Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(MOSAIC_GAP),
        ) {
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(MOSAIC_GAP)) {
                CoverSlot(covers[0], Modifier.weight(1f).fillMaxHeight())
                CoverSlot(covers[1], Modifier.weight(1f).fillMaxHeight())
            }
            if (covers.size == 3) {

                CoverSlot(covers[2], Modifier.weight(1f).fillMaxWidth())
            } else {
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(MOSAIC_GAP)) {
                    CoverSlot(covers[2], Modifier.weight(1f).fillMaxHeight())
                    CoverSlot(covers[3], Modifier.weight(1f).fillMaxHeight())
                }
            }
        }
    }
}

@Composable
private fun CoverSlot(book: Book?, modifier: Modifier) {
    if (book == null) {
        Box(modifier.fillMaxSize().background(IReadColor.Divider.copy(alpha = 0.35f)))
        return
    }
    Box(modifier.fillMaxSize()) {
        CoverPlaceholder(
            book = book,
            modifier = Modifier.fillMaxSize(),
            shape = RectangleShape,
            elevation = 0.dp,
            showInitial = false,

            bucket = CoverBucket.LIST,
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.55f)
                .align(Alignment.TopCenter)
                .background(MOSAIC_TOP_GRADIENT),
        )
        Text(
            text = book.title,
            color = Color.White,
            style = IReadType.Caption.copy(fontSize = 9.sp, lineHeight = 12.sp, fontWeight = FontWeight.Medium),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(start = 4.dp, end = 4.dp, top = 4.dp),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun BookListRow(
    book: Book,
    selected: Boolean,
    selectionMode: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {

    Row(
        modifier = modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,

                onLongClickLabel = "长按管理这本书",
                role = Role.Button,
            )
            .padding(horizontal = IReadSpacing.screenHorizontal, vertical = IReadSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(IReadSize.listThumbWidth, IReadSize.listThumbHeight)
                .clip(CoverShape),
        ) {
            CoverPlaceholder(
                book = book,
                elevation = 2.dp,
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(if (book.sourceState == SourceState.OK) 1f else 0.55f),

                fullTitle = true,
                compact = true,

                bucket = CoverBucket.LIST,
            )

            val thumbBadge: String? = when {
                book.readState == ReadState.FINISHED -> "已读"
                book.progressPercent > 0 -> "${book.progressPercent}%"
                else -> null
            }
            if (thumbBadge != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(3.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xF2FFFEFA))
                        .padding(horizontal = 4.dp, vertical = 1.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = thumbBadge,
                        color = Color(0xFF303036),

                        style = IReadType.Caption.copy(fontSize = 11.sp),
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
            if (selectionMode) SelectionOverlay(selected)
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = IReadSpacing.md),
        ) {
            Text(
                text = book.title,

                style = IReadType.Body.copy(fontSize = 14.sp, fontWeight = FontWeight.Medium),
                color = IReadColor.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            Text(
                text = buildString {
                    if (book.author.isNotBlank()) append(book.author).append(" · ")
                    append(if (book.format == BookFormat.EPUB) "EPUB" else "TXT")

                    formatFileSize(book.fileSize).takeIf { it.isNotEmpty() }
                        ?.let { append(" · ").append(it) }
                },
                style = IReadType.Caption,
                color = IReadColor.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 1.dp),
            )

            val failed = book.sourceState != SourceState.OK
            val progress = progressLineOf(book)
            if (failed) {
                Text(
                    text = "源文件失效 · 点按可重新关联",
                    style = IReadType.Caption.copy(fontSize = 13.sp),
                    color = MaterialTheme.colorScheme.error,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = IReadSpacing.xs),
                )
            } else if (progress != null) {
                Text(
                    text = progress,
                    style = IReadType.Caption.copy(fontSize = 13.sp),
                    color = IReadColor.TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = IReadSpacing.xs),
                )
            }

            if (!failed && book.progressPercent > 0) {
                ProgressBarLine(
                    fraction = book.progressPercent / 100f,
                    modifier = Modifier.padding(top = IReadSpacing.sm),
                )
            }
        }

    }
}

private fun progressLineOf(book: Book): String? {
    val parts = buildList {
        if (book.progressPercent > 0) add("已读 ${book.progressPercent}%")
        val chapter = book.lastChapterIndex?.takeIf { it >= 0 }
        if (chapter != null && book.chapterCount > 0) add("第 ${chapter + 1} 章")
        book.lastChapterTitle?.takeIf { it.isNotBlank() }?.let { add(it) }
        if (book.readState == ReadState.FINISHED) add("已读")
    }
    return parts.takeIf { it.isNotEmpty() }?.joinToString(" · ")
}

@Composable
private fun ProgressBarLine(fraction: Float, modifier: Modifier = Modifier) {
    val ratio = fraction.coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(2.dp)
            .clip(RoundedCornerShape(1.dp))
            .background(IReadColor.Divider),
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(ratio)
                .clip(RoundedCornerShape(1.dp))
                .background(IReadColor.Brand),
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun GroupListRow(
    group: Group,
    covers: List<Book>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
) {

    Row(
        modifier = modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,

                onLongClickLabel = "长按管理这个分组",
                role = Role.Button,
            )
            .padding(horizontal = IReadSpacing.screenHorizontal, vertical = IReadSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(IReadSize.listThumbWidth, IReadSize.listThumbHeight)

                .shadow(elevation = 2.dp, shape = CoverShape, clip = false)
                .clip(CoverShape)
                .background(IReadColor.ContentCard),
        ) {
            if (covers.isEmpty()) {

                GlyphFolder(
                    tint = IReadColor.TextSecondary.copy(alpha = 0.6f),
                    modifier = Modifier.align(Alignment.Center).size(IReadIconSize.lg),
                )
            } else {
                Column(Modifier.fillMaxSize()) {
                    Row(Modifier.weight(1f)) {
                        CoverSlot(covers.getOrNull(0), Modifier.weight(1f))
                        CoverSlot(covers.getOrNull(1), Modifier.weight(1f))
                    }
                    Row(Modifier.weight(1f)) {
                        CoverSlot(covers.getOrNull(2), Modifier.weight(1f))
                        CoverSlot(covers.getOrNull(3), Modifier.weight(1f))
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .padding(start = IReadSpacing.md),
        ) {
            Text(
                text = group.name,

                style = IReadType.Body.copy(fontSize = 14.sp, fontWeight = FontWeight.Medium),
                color = IReadColor.TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "分组 · ${group.memberCount} 本书",
                style = IReadType.Caption,
                color = IReadColor.TextSecondary,
                modifier = Modifier.padding(top = 1.dp),
            )
            Text(
                text = groupPreviewOf(group, covers),
                style = IReadType.Caption.copy(fontSize = 13.sp),
                color = IReadColor.TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = IReadSpacing.xs),
            )
        }

        GlyphChevronRight(
            tint = IReadColor.TextSecondary.copy(alpha = 0.7f),
            modifier = Modifier.padding(start = IReadSpacing.sm).size(IReadIconSize.md),
        )
    }
}

private fun groupPreviewOf(group: Group, covers: List<Book>): String {
    if (covers.isEmpty()) return "空分组 · 点击查看"
    val names = covers.take(2).map { it.title }.filter { it.isNotBlank() }
    val head = names.joinToString("、")
    val more = group.memberCount > names.size
    return buildString {
        append(head.ifEmpty { "${group.memberCount} 本书" })
        if (more) append(" 等 ${group.memberCount} 本")
        append(" · 点击查看")
    }
}

private val COVER_SPINE_RADIUS = 6.dp
private val COVER_OUTER_RADIUS = 10.dp

internal fun Modifier.coverClipNoLayer(): Modifier = drawWithCache {
    val spine = COVER_SPINE_RADIUS.toPx()
    val outer = COVER_OUTER_RADIUS.toPx()
    val path = androidx.compose.ui.graphics.Path().apply {
        addRoundRect(
            androidx.compose.ui.geometry.RoundRect(
                rect = androidx.compose.ui.geometry.Rect(0f, 0f, size.width, size.height),
                topLeft = androidx.compose.ui.geometry.CornerRadius(spine, spine),
                topRight = androidx.compose.ui.geometry.CornerRadius(outer, outer),
                bottomRight = androidx.compose.ui.geometry.CornerRadius(outer, outer),
                bottomLeft = androidx.compose.ui.geometry.CornerRadius(spine, spine),
            ),
        )
    }
    onDrawWithContent {
        clipPath(path) { this@onDrawWithContent.drawContent() }
    }
}

internal val CoverShape: Shape = RoundedCornerShape(
    topStart = COVER_SPINE_RADIUS,
    bottomStart = COVER_SPINE_RADIUS,
    topEnd = COVER_OUTER_RADIUS,
    bottomEnd = COVER_OUTER_RADIUS,
)

@Composable
internal fun CoverPlaceholder(
    book: Book,
    modifier: Modifier = Modifier,
    shape: Shape = CoverShape,

    elevation: Dp = 3.dp,
    showInitial: Boolean = true,

    fullTitle: Boolean = true,

    clipSelf: Boolean = true,

    compact: Boolean = false,

    bucket: CoverBucket = CoverBucket.GRID,
) {

    val gradientIndex = Math.floorMod(book.title.hashCode(), COVER_GRADIENTS.size)
    val gradient = COVER_GRADIENTS[gradientIndex]

    val gradientBrush = COVER_BRUSHES[gradientIndex]

    val cover = rememberCover(book.coverPath, bucket)

    val darkTheme = IReadColor.AppBackground.luminance() < 0.3f
    val shadowColor = if (darkTheme) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.30f)
    Box(
        modifier = modifier

            .then(
                if (elevation > 0.dp) {
                    Modifier.shadow(
                        elevation = elevation,
                        shape = shape,
                        clip = false,
                        ambientColor = shadowColor,
                        spotColor = shadowColor,
                    )
                } else {
                    Modifier
                },
            )
            .then(if (clipSelf) Modifier.clip(shape) else Modifier)
            .background(gradientBrush)
            .then(
                if (darkTheme) {
                    Modifier.border(0.5.dp, Color.White.copy(alpha = 0.10f), shape)
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (cover != null) {
            Image(
                bitmap = cover,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        } else if (showInitial && book.title.isNotEmpty()) {
            if (fullTitle) {

                Box(Modifier.fillMaxSize()) {

                    Image(
                        bitmap = remember(gradientIndex) { CoverSurfacePainter.of(gradientIndex) },
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.FillBounds,
                    )

                    val baseLum = (gradient.first.luminance() + gradient.second.luminance()) / 2f
                    val textureInk = if (baseLum > 0.35f) Color.Black else Color.White
                    CoverTexture(
                        seed = book.title.hashCode(),
                        color = textureInk,
                        modifier = Modifier.fillMaxSize(),
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(start = 9.dp, end = 8.dp, top = 12.dp, bottom = 8.dp),
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = book.title,

                            fontSize = (if (compact) 9f else 14f).sp,
                            lineHeight = (if (compact) 12f else 20f).sp,
                            fontWeight = FontWeight.Medium,
                            color = CoverInk.copy(alpha = 0.95f),
                            textAlign = TextAlign.Start,

                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (!compact) {

                            val footer = remember(book.format, book.author) {
                                buildAnnotatedString {
                                    withStyle(SpanStyle(fontSize = 8.sp, color = CoverInk.copy(alpha = 0.55f))) {
                                        append(if (book.format == BookFormat.EPUB) "EPUB" else "TXT")
                                    }
                                    val author = book.author?.takeIf { it.isNotBlank() }
                                    if (author != null) {
                                        withStyle(SpanStyle(fontSize = 9.sp, color = CoverInk.copy(alpha = 0.72f))) {
                                            append("  "); append(author)
                                        }
                                    }
                                }
                            }
                            Text(
                                text = footer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            } else {
                Text(
                    text = book.title.take(1),
                    fontSize = 22.sp,
                    color = CoverInk.copy(alpha = 0.55f),
                )
            }
        }
    }
}

@Composable
private fun CoverTexture(
    seed: Int,
    color: Color,
    modifier: Modifier = Modifier,
) {

    val pattern = CoverTextureGeometry.patternOf(seed)
    val bitmap = remember(pattern, color) {
        CoverTexturePainter.of(pattern, darkInk = color.luminance() < 0.5f)
    }
    Image(
        bitmap = bitmap,
        contentDescription = null,
        modifier = modifier,

        contentScale = ContentScale.FillBounds,
    )
}

@Composable
private fun StateBadge(
    text: String,
    modifier: Modifier = Modifier,
    container: Color = Color.Black.copy(alpha = 0.5f),
    contentColor: Color = Color.White,
) {
    Box(
        modifier = modifier
            .padding(IReadSpacing.xs)
            .clip(RoundedCornerShape(IReadRadius.sm))
            .background(container)
            .padding(horizontal = 5.dp, vertical = 2.dp),
    ) {

        Text(text = text, color = contentColor, style = IReadType.Caption)
    }
}

@Composable
internal fun SelectionOverlay(selected: Boolean) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(if (selected) IReadColor.Brand.copy(alpha = 0.18f) else Color.Black.copy(alpha = 0.08f)),
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(IReadSpacing.xs)
                .size(18.dp)
                .clip(CircleShape)
                .background(if (selected) IReadColor.Brand else Color.White.copy(alpha = 0.85f)),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) {
                Text(text = "✓", color = Color.White, fontSize = 11.sp)
            }
        }
    }
}

internal fun formatFileSize(bytes: Long, emptyWhenUnknown: Boolean = false): String = when {
    bytes <= 0L -> if (emptyWhenUnknown) "" else "未知"
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> "${bytes / 1024} KB"
    else -> String.format(java.util.Locale.US, "%.1f MB", bytes / 1024.0 / 1024.0)
}

internal val COVER_GRADIENTS: List<Pair<Color, Color>> = listOf(

    Color(0xFF24364C) to Color(0xFF132234),
    Color(0xFFA46E58) to Color(0xFF66473E),
    Color(0xFFE6C16D) to Color(0xFFB77C3D),
    Color(0xFF718A78) to Color(0xFF3E5B4C),
    Color(0xFF7B8191) to Color(0xFF454A5B),
    Color(0xFFC8C5BD) to Color(0xFF918D85),
    Color(0xFFC47754) to Color(0xFF7C3E35),
    Color(0xFF7280AD) to Color(0xFF343F70),
)

private val CoverInk = Color(0xFFFFFFFF)

private val MOSAIC_TOP_GRADIENT: Brush = Brush.verticalGradient(
    0f to Color.Black.copy(alpha = 0.45f),
    1f to Color.Transparent,
)

private val COVER_BRUSHES: List<Brush> =
    COVER_GRADIENTS.map { (from, to) -> Brush.verticalGradient(listOf(from, to)) }

@Composable
internal fun ShelfDivider(modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .height(1.dp)
            .padding(start = IReadSize.listThumbWidth + IReadSpacing.md + IReadSpacing.screenHorizontal)
            .background(IReadColor.Divider),
    )
}

internal fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return ""
    val kb = bytes / 1024.0
    return when {
        kb < 1.0 -> "$bytes B"
        kb < 1024.0 -> "${kb.toLong()} KB"
        else -> {
            val mb = kb / 1024.0

            val rounded = kotlin.math.round(mb * 10) / 10.0
            if (rounded == rounded.toLong().toDouble()) "${rounded.toLong()} MB" else "$rounded MB"
        }
    }
}
