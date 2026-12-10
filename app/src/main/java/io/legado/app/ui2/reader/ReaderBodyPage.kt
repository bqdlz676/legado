package io.legado.app.ui2.reader

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import io.legado.app.ui2.reader.paging.PagedPage
import io.legado.app.ui2.skin.spec.SkinSpec
import io.legado.app.ui2.typo.metric.TypeMetrics

/**
 * 新皮正文页渲染：把分页器产出的 [PagedPage] 逐行画进纸面。
 *
 * - 字号 / 行高 / 字距 / 字重一律取自皮肤契约 [SkinSpec.type] 与 [metrics]，组件内不写死；
 * - 段落首行（[PagedLine.paragraphStart]）按 [TypeMetrics.paragraphIndentEm] 缩进两字符，其余行顶格；
 * - 颜色取 `textPrimary`；纸面 / 页影 / 折角层由 [ReaderSkinHost] 外壳负责，本件只管文本。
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

    Column(modifier = modifier) {
        page.lines.forEach { line ->
            BasicText(
                text = line.text,
                modifier = if (line.paragraphStart) Modifier.padding(start = indentDp) else Modifier,
                style = textStyle,
            )
        }
    }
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
