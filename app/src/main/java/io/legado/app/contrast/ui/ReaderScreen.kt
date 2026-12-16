package io.legado.app.contrast.ui

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.contrast.data.Book
import io.legado.app.contrast.data.ContextAnchor
import io.legado.app.contrast.data.SeedRepository
import io.legado.app.contrast.design.Tokens
import kotlinx.coroutines.launch
import kotlin.math.pow

@Composable
fun ReaderScreen(
    repo: SeedRepository,
    book: Book,
    onBack: () -> Unit,
    onChronology: () -> Unit,
) {
    var retry by remember(book.id) { mutableIntStateOf(0) }
    val state = remember(book.id, retry) {
        val t = repo.bookText(book)
        when {
            t == null -> UiState.Error("篇章缺失：${book.asset}（已兜底，不崩溃）")
            VerticalTextPages.normalize(t).isEmpty() -> UiState.Empty
            else -> UiState.Ready(t)
        }
    }
    Column(Modifier.fillMaxSize()) {
        ScreenTopBar(
            title = book.title,
            onBack = onBack,
            trailing = {
                InkText(
                    "纪年",
                    Modifier
                        .inkButton(onChronology, RoundedCornerShape(Tokens.RADIUS_CHIP.dp))
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    color = Tokens.TextAccent,
                    sizeSp = 14f,
                )
            },
        )
        StateFrame(state = state, emptyText = "此卷暂无正文", onRetry = { retry++ }) { text ->
            ReaderBody(repo, book, text)
        }
    }
}

@Composable
private fun ReaderBody(repo: SeedRepository, book: Book, raw: String) {
    val flat = remember(raw) { VerticalTextPages.normalize(raw) }
    val density = LocalDensity.current
    val charPx = with(density) { Tokens.VERTICAL_FONT_SP.sp.toPx() }
    val marginPx = with(density) { Tokens.SPACE_PAGE.dp.toPx() }
    val footerPx = with(density) { 58.dp.toPx() }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w = constraints.maxWidth.toFloat()
        val h = (constraints.maxHeight.toFloat() - footerPx).coerceAtLeast(1f)
        val grid = remember(w, h, charPx, marginPx) {
            VerticalGrid.of(w, h, charPx, marginPx, Tokens.COLUMN_SPACING_RATIO, Tokens.LINE_SPACING_RATIO)
        }
        val pages = remember(flat, grid.capacity) { VerticalTextPages.paginate(flat, grid.capacity) }
        val lastPage = (pages.size - 1).coerceAtLeast(0)
        var page by remember(book.id) { mutableIntStateOf(0) }
        val safePage = page.coerceIn(0, lastPage)
        val pageText = pages.getOrElse(safePage) { "" }
        val cells = remember(pageText, grid) { grid.layout(pageText) }
        var selection by remember(book.id) { mutableStateOf<Selected?>(null) }
        val splitAt = remember(flat) { flat.indexOf("僖公三十年") }
        val anchorYear = when {
            book.id == "lunyu" -> -500
            splitAt >= 0 && safePage * grid.capacity >= splitAt -> -630
            else -> -722
        }

        // 翻页：下一页从右滑入、上一页从左滑入（350ms，GL-035 EasePageTurn）。
        val slide = remember { Animatable(0f) }
        var prevPage by remember { mutableIntStateOf(safePage) }
        LaunchedEffect(safePage) {
            val dir = if (safePage >= prevPage) 1f else -1f
            prevPage = safePage
            selection = null
            slide.snapTo(dir * w * 0.55f)
            slide.animateTo(0f, tween(durationMillis = Tokens.DUR_PAGE, easing = Tokens.EasePageTurn))
        }
        // 点字墨爆：0–200ms 朱砂冲击环 + 暖金闪光。
        val ripple = remember { Animatable(1f) }
        var rippleAt by remember { mutableStateOf(Offset.Zero) }
        val scope = rememberCoroutineScope()

        Column(Modifier.fillMaxSize()) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(grid, pageText, safePage, pages.size, flat, book.id) {
                            detectTapGestures { off ->
                                val cell = grid.hitTest(cells, off.x, off.y)
                                if (cell != null) {
                                    val g = safePage * grid.capacity + cell.index
                                    val term = VerticalTextPages.termCovering(flat, g, repo.terms)
                                    selection = Selected(g, cell.ch, term)
                                    rippleAt = Offset(
                                        grid.cellLeft(cell.col) + grid.charSize / 2f,
                                        grid.baselineY(cell.row) - grid.charSize / 2f,
                                    )
                                    scope.launch {
                                        ripple.snapTo(0f)
                                        ripple.animateTo(1f, tween(durationMillis = Tokens.DUR_MASK, easing = Tokens.EasePageTurn))
                                    }
                                } else {
                                    // 点空白翻页：左半 → 下一页，右半 → 上一页（保留 V1 行为）。
                                    selection = null
                                    val next = if (off.x < w / 2f) safePage + 1 else safePage - 1
                                    if (next in 0..lastPage) page = next
                                }
                            }
                        },
                ) {
                    drawReaderPage(grid, cells, selection, safePage, slide.value, ripple.value, rippleAt)
                }
                val sel = selection
                if (sel != null) {
                    val local = sel.global - safePage * grid.capacity
                    val hit = cells.firstOrNull { it.index == local }
                    if (hit != null) {
                        val cx = grid.cellLeft(hit.col) + grid.charSize / 2f
                        val cy = grid.baselineY(hit.row) - grid.charSize / 2f
                        Bubble(
                            repo = repo,
                            sel = sel,
                            anchor = ContextAnchor(book.id, anchorYear),
                            anchorPx = Offset(cx, cy),
                            boundsW = w,
                            boundsH = h,
                            onClose = { selection = null },
                        )
                    }
                }
            }
            ReaderFooter(
                safePage = safePage,
                pages = pages.size,
                onPrev = { if (safePage > 0) page = safePage - 1 },
                onNext = { if (safePage < lastPage) page = safePage + 1 },
            )
        }
    }
}

/**
 * 阅读页绘制：双线版框 + 界栏 + 选中字暖金辉光与朱砂括角 + 点字墨爆冲击环 + 竖排正文。
 * 版式常量全部取 VerticalGrid（列距 2.5×字宽、行距 1.8×字宽、列自右向左）。
 */
private fun DrawScope.drawReaderPage(
    grid: VerticalGrid,
    cells: List<VerticalCell>,
    selection: Selected?,
    safePage: Int,
    slideX: Float,
    ripple: Float,
    rippleAt: Offset,
) {
    val px = 1.dp.toPx()
    val blockLeft = grid.right - grid.cols * grid.colPitch
    val blockTop = grid.top
    val blockRight = grid.right
    val blockBottom = grid.top + grid.rows * grid.rowPitch
    val pad = 6f * px
    val coop = Tokens.BrandCopper

    // 版框：外粗内细双线（四边略放宽一点，包住列间界栏）。
    val frameLeft = blockLeft - pad
    val frameTop = blockTop - pad
    val frameW = blockRight - blockLeft + pad * 2f
    val frameH = blockBottom - blockTop + pad * 2f
    drawRect(coop.copy(alpha = 0.32f), Offset(frameLeft, frameTop), Size(frameW, frameH), style = Stroke(1.2f * px))
    drawRect(
        coop.copy(alpha = 0.16f),
        Offset(frameLeft + 3f * px, frameTop + 3f * px),
        Size(frameW - 6f * px, frameH - 6f * px),
        style = Stroke(0.7f * px),
    )
    // 界栏：每两列之间一根极淡竖线（古籍界行）。
    for (c in 1 until grid.cols) {
        val x = grid.right - c * grid.colPitch
        drawLine(Tokens.ColorDivider, Offset(x, blockTop - pad * 0.5f), Offset(x, blockBottom + pad * 0.5f), strokeWidth = 1f * px)
    }

    translate(left = slideX) {
        val sel = selection
        if (sel != null) {
            val local = sel.global - safePage * grid.capacity
            val hit = cells.firstOrNull { it.index == local }
            if (hit != null) {
                val cx = grid.cellLeft(hit.col) + grid.charSize / 2f
                val cy = grid.baselineY(hit.row) - grid.charSize / 2f
                // 选中字：暖金辉光（GL-027 color-glow）+ 四角朱砂括角。
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(Tokens.ColorGlow, Tokens.BrandGold.copy(alpha = 0.14f), Color.Transparent),
                        center = Offset(cx, cy),
                        radius = grid.charSize * 1.35f,
                    ),
                    radius = grid.charSize * 1.35f,
                    center = Offset(cx, cy),
                )
                val half = grid.charSize * 0.62f
                val k = grid.charSize * 0.28f
                val sw = 1.6f * px
                val l = cx - half
                val t = cy - half
                val r = cx + half
                val b = cy + half
                val sc = Tokens.TextAccent
                drawLine(sc, Offset(l, t + k), Offset(l, t), sw)
                drawLine(sc, Offset(l, t), Offset(l + k, t), sw)
                drawLine(sc, Offset(r - k, t), Offset(r, t), sw)
                drawLine(sc, Offset(r, t), Offset(r, t + k), sw)
                drawLine(sc, Offset(l, b - k), Offset(l, b), sw)
                drawLine(sc, Offset(l, b), Offset(l + k, b), sw)
                drawLine(sc, Offset(r - k, b), Offset(r, b), sw)
                drawLine(sc, Offset(r, b), Offset(r, b - k), sw)
            }
        }

        // 点字墨爆：冲击环从字心扩散到 60dp，边扩边淡。
        if (ripple < 1f) {
            val ease = 1f - (1f - ripple).pow(3)
            val rr = 60f.dp.toPx() * ease
            drawCircle(Tokens.TextAccent.copy(alpha = 0.45f * (1f - ripple)), rr, rippleAt, style = Stroke(2f * px))
            drawCircle(Tokens.BrandGold.copy(alpha = 0.35f * (1f - ripple)), rr * 0.72f, rippleAt, style = Stroke(1.2f * px))
            drawCircle(Tokens.BrandGold.copy(alpha = 0.5f * (1f - ripple)), grid.charSize * 0.95f, rippleAt)
        }

        // 竖排正文：字体统一系统 serif，选中字转朱砂。
        drawIntoCanvas { canvas ->
            val native = canvas.nativeCanvas
            val ink = Paint().apply {
                isAntiAlias = true
                textSize = grid.charSize
                color = Tokens.TextPrimary.toArgb()
                typeface = Typeface.SERIF
            }
            for (c in cells) {
                val isSel = sel != null && (safePage * grid.capacity + c.index) == sel.global
                ink.color = if (isSel) Tokens.TextAccent.toArgb() else Tokens.TextPrimary.toArgb()
                native.drawText(c.ch, grid.cellLeft(c.col), grid.baselineY(c.row), ink)
            }
        }
    }
}

@Composable
private fun ReaderFooter(
    safePage: Int,
    pages: Int,
    onPrev: () -> Unit,
    onNext: () -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = Tokens.SPACE_PAGE.dp),
    ) {
        // 蚕丝金线进度：已读段暖金，线上浮一粒朱砂圆点。
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(8.dp),
        ) {
            val cy = size.height / 2f
            val frac = if (pages <= 1) 1f else safePage.toFloat() / (pages - 1).toFloat()
            drawLine(
                Tokens.ColorDivider, Offset(0f, cy), Offset(size.width, cy),
                strokeWidth = 1.5f.dp.toPx(), cap = StrokeCap.Round,
            )
            drawLine(
                Tokens.BrandGold, Offset(0f, cy), Offset(size.width * frac, cy),
                strokeWidth = 2f.dp.toPx(), cap = StrokeCap.Round,
            )
            drawCircle(Tokens.TextAccent.copy(alpha = 0.25f), 7f.dp.toPx(), Offset(size.width * frac, cy))
            drawCircle(Tokens.TextAccent, 3.5f.dp.toPx(), Offset(size.width * frac, cy))
        }
        Row(
            Modifier
                .fillMaxWidth()
                .height(44.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            InkText(
                "‹ 上一页",
                Modifier
                    .inkButton(onPrev, RoundedCornerShape(Tokens.RADIUS_CHIP.dp))
                    .padding(horizontal = 6.dp, vertical = 8.dp),
                color = if (safePage > 0) Tokens.TextSecondary else Tokens.TextTertiary,
                sizeSp = 13f,
            )
            Spacer(Modifier.weight(1f))
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                InkText(
                    "第 ${safePage + 1} / ${pages.coerceAtLeast(1)} 页",
                    color = Tokens.TextSecondary,
                    sizeSp = 12f,
                    lineHeightSp = 16f,
                    letterSpacingSp = 1f,
                )
                InkText("点字出注 · 点空白翻页", color = Tokens.TextTertiary, sizeSp = 10f, lineHeightSp = 14f)
            }
            Spacer(Modifier.weight(1f))
            InkText(
                "下一页 ›",
                Modifier
                    .inkButton(onNext, RoundedCornerShape(Tokens.RADIUS_CHIP.dp))
                    .padding(horizontal = 6.dp, vertical = 8.dp),
                color = if (safePage < pages - 1) Tokens.TextSecondary else Tokens.TextTertiary,
                sizeSp = 13f,
            )
        }
    }
}