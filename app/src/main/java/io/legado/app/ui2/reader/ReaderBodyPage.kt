package io.legado.app.ui2.reader

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.core.lexicon.unresolved.PendingSpan
import io.legado.app.ui2.reader.paging.PagedPage
import io.legado.app.ui2.reader.unresolved.UnresolvedBridge
import io.legado.app.ui2.skin.spec.SkinSpec
import io.legado.app.ui2.typo.metric.TypeMetrics

/**
 * 新皮正文页渲染：把分页器产出的 [PagedPage] 逐行画进纸面。
 *
 * - 字号 / 行高 / 字距 / 字重一律取自皮肤契约 [SkinSpec.type] 与 [metrics]，组件内不写死；
 * - 段落首行（[PagedLine.paragraphStart]）按 [TypeMetrics.paragraphIndentEm] 缩进两字符，其余行顶格；
 * - 颜色取 `textPrimary`；纸面 / 页影 / 折角层由 [ReaderSkinHost] 外壳负责，本件只管文本；
 * - 待考片段（core 对账 PENDING 段）在词下加虚线下划线并可点，点击经 [UnresolvedBridge]
 *   打开档案卡 Sheet；标注口径对齐老皮 `ContentTextView.drawPending`。
 */
@Composable
fun ReaderBodyPage(
    page: PagedPage,
    metrics: TypeMetrics,
    spec: SkinSpec,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val fontSizeSp = metrics.fontSizeSp
    val lineHeightSp = fontSizeSp * metrics.lineHeightMultiplier
    val indentSp = fontSizeSp * metrics.paragraphIndentEm
    val indentDp = with(density) { indentSp.sp.toDp() }
    val letterSpacingSp = fontSizeSp * metrics.letterSpacingEm

    val textStyle = TextStyle(
        color = Color(spec.palette.textPrimary),
        fontSize = fontSizeSp.sp,
        lineHeight = lineHeightSp.sp,
        letterSpacing = letterSpacingSp.sp,
        fontWeight = FontWeight(spec.type.bodyWeight),
    )
    val pendingStyle = textStyle.copy(color = Color(spec.palette.accent))

    Column(modifier = modifier) {
        page.lines.forEach { line ->
            val spans = UnresolvedBridge.pendingSpans(line.text)
            val runs = buildRuns(line.text, spans)
            FlowRow(
                modifier = if (line.paragraphStart) Modifier.padding(start = indentDp) else Modifier,
                horizontalArrangement = Arrangement.spacedBy(0.dp),
            ) {
                runs.forEach { run ->
                    when (run) {
                        is BodyRun.Plain -> BasicText(text = run.text, style = textStyle)
                        is BodyRun.Pending -> PendingChip(
                            text = run.text,
                            style = pendingStyle,
                            accent = Color(spec.palette.accent),
                            onClick = { UnresolvedBridge.openSheet(run.span) },
                        )
                    }
                }
            }
        }
    }
}

/** 待考片段行内块：词下虚线 + 可点；按压不改状态，点击交桥接开 Sheet。 */
@Composable
private fun PendingChip(
    text: String,
    style: TextStyle,
    accent: Color,
    onClick: () -> Unit,
) {
    val density = LocalDensity.current
    val dashPx = with(density) { 4.dp.toPx() }
    val gapPx = with(density) { 3.dp.toPx() }
    val strokePx = with(density) { 1.3.dp.toPx() }
    BasicText(
        text = text,
        style = style,
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(bottom = 2.dp)
            .drawBehind {
                val y = size.height - with(density) { 1.dp.toPx() }
                var x = 0f
                while (x < size.width) {
                    val endX = minOf(x + dashPx, size.width)
                    drawLine(
                        color = accent,
                        start = Offset(x, y),
                        end = Offset(endX, y),
                        strokeWidth = strokePx,
                    )
                    x += dashPx + gapPx
                }
            },
    )
}

/** 行内分段模型：纯文本段 / 待考段；待考段保留对账区间供点击开 Sheet。 */
private sealed interface BodyRun {
    data class Plain(val text: String) : BodyRun
    data class Pending(val text: String, val span: PendingSpan) : BodyRun
}

/**
 * 按对账区间把一行文本切成纯文本段与待考段；区间按起点排序，越界区间忽略。
 * 待考偏移为行本地偏移，与分页器页内起止偏移体系一致。
 */
private fun buildRuns(text: String, spans: List<PendingSpan>): List<BodyRun> {
    val out = mutableListOf<BodyRun>()
    var cursor = 0
    spans.sortedBy { it.start }.forEach { span ->
        val start = span.start.coerceIn(0, text.length)
        val end = span.end.coerceIn(start, text.length)
        if (start <= cursor) {
            cursor = end
            return@forEach
        }
        if (start > cursor) out += BodyRun.Plain(text.substring(cursor, start))
        out += BodyRun.Pending(text.substring(start, end), span)
        cursor = end
    }
    if (cursor < text.length) out += BodyRun.Plain(text.substring(cursor))
    return out
}

/**
 * 页码脚注：右下角 `第 n / N 页`，`textTertiary` 0.6 alpha；空章 / 单页同样显示。
 * 与 [ReaderBodyPage] 分层，不参与正文排版高度。
 */
@Composable
fun ReaderPageFooter(
    pageIndex: Int,
    pageCount: Int,
    spec: SkinSpec,
    modifier: Modifier = Modifier,
) {
    BasicText(
        text = "第 ${pageIndex + 1} / $pageCount 页",
        modifier = modifier,
        style = TextStyle(
            color = Color(spec.palette.textTertiary).copy(alpha = 0.6f),
            fontSize = 12.sp,
        ),
    )
}
