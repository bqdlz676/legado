package io.legado.app.contrast.ui

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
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
    Column(
        Modifier
            .fillMaxSize()
            .background(Tokens.BgPage),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = Tokens.SPACE_PAGE.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            InkText(
                "‹ 书架",
                Modifier
                    .tapable(onBack)
                    .padding(vertical = 4.dp),
                color = Tokens.TextSecondary,
                sizeSp = 15f,
            )
            Spacer(Modifier.weight(1f))
            InkText(book.title, sizeSp = 17f, weight = FontWeight.SemiBold)
            Spacer(Modifier.weight(1f))
            InkText(
                "纪年",
                Modifier
                    .tapable(onChronology)
                    .padding(vertical = 4.dp),
                color = Tokens.TextAccent,
                sizeSp = 15f,
            )
        }
        InkDivider(Modifier.padding(horizontal = Tokens.SPACE_PAGE.dp))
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
    val footerPx = with(density) { 44.dp.toPx() }
    var page by remember(book.id) { mutableIntStateOf(0) }
    var selection by remember(book.id) { mutableStateOf<Selected?>(null) }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w = constraints.maxWidth.toFloat()
        val h = (constraints.maxHeight.toFloat() - footerPx).coerceAtLeast(1f)
        val grid = remember(w, h, charPx, marginPx) {
            VerticalGrid.of(w, h, charPx, marginPx, Tokens.COLUMN_SPACING_RATIO, Tokens.LINE_SPACING_RATIO)
        }
        val pages = remember(flat, grid.capacity) { VerticalTextPages.paginate(flat, grid.capacity) }
        val lastPage = (pages.size - 1).coerceAtLeast(0)
        val safePage = page.coerceIn(0, lastPage)
        val pageText = pages.getOrElse(safePage) { "" }
        val cells = remember(pageText, grid) { grid.layout(pageText) }
        val splitAt = remember(flat) { flat.indexOf("僖公三十年") }
        val anchorYear = when {
            book.id == "lunyu" -> -500
            splitAt >= 0 && safePage * grid.capacity >= splitAt -> -630
            else -> -722
        }

        Column(Modifier.fillMaxSize()) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .weight(1f),
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(grid, pageText, safePage, pages.size) {
                            detectTapGestures { off ->
                                val cell = grid.hitTest(cells, off.x, off.y)
                                if (cell != null) {
                                    val g = safePage * grid.capacity + cell.index
                                    val term = VerticalTextPages.termCovering(flat, g, repo.terms)
                                    selection = Selected(g, cell.ch, term)
                                } else if (off.x < w / 2f) {
                                    page = (safePage + 1).coerceAtMost(lastPage)
                                } else {
                                    page = (safePage - 1).coerceAtLeast(0)
                                }
                            }
                        },
                ) {
                    drawIntoCanvas { canvas ->
                        val native = canvas.nativeCanvas
                        // 选中字先铺一层暖金辉光（GL-027 color-glow）
                        val sel = selection
                        if (sel != null) {
                            val local = sel.global - safePage * grid.capacity
                            val hit = cells.firstOrNull { it.index == local }
                            if (hit != null) {
                                val glow = Paint().apply {
                                    isAntiAlias = true
                                    color = Tokens.ColorGlow.toArgb()
                                }
                                val cx = grid.cellLeft(hit.col) + grid.charSize / 2f
                                val cy = grid.baselineY(hit.row) - grid.charSize / 2f
                                native.drawCircle(cx, cy, grid.charSize * 1.05f, glow)
                            }
                        }
                        val ink = Paint().apply {
                            isAntiAlias = true
                            textSize = grid.charSize
                            color = Tokens.TextPrimary.toArgb()
                            typeface = Typeface.SERIF
                        }
                        for (c in cells) {
                            native.drawText(c.ch, grid.cellLeft(c.col), grid.baselineY(c.row), ink)
                        }
                    }
                }
                val sel = selection
                if (sel != null) {
                    Box(Modifier.align(Alignment.BottomCenter)) {
                        Bubble(repo, sel, ContextAnchor(book.id, anchorYear), onClose = { selection = null })
                    }
                }
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .padding(horizontal = Tokens.SPACE_PAGE.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                InkText(
                    "上一页",
                    Modifier
                        .tapable { page = (safePage - 1).coerceAtLeast(0) }
                        .padding(vertical = 8.dp, horizontal = 4.dp),
                    color = if (safePage > 0) Tokens.TextSecondary else Tokens.TextTertiary,
                    sizeSp = 13f,
                )
                Spacer(Modifier.weight(1f))
                InkText(
                    "第 ${safePage + 1} / ${pages.size} 页 · 点字出注 · 空白处翻页",
                    color = Tokens.TextTertiary,
                    sizeSp = 11f,
                )
                Spacer(Modifier.weight(1f))
                InkText(
                    "下一页",
                    Modifier
                        .tapable { page = (safePage + 1).coerceAtMost(lastPage) }
                        .padding(vertical = 8.dp, horizontal = 4.dp),
                    color = if (safePage < lastPage) Tokens.TextSecondary else Tokens.TextTertiary,
                    sizeSp = 13f,
                )
            }
        }
    }
}