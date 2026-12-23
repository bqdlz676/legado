package io.legado.app.ui.map.crossing

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.map.crossing.engine.AarDigest
import io.legado.app.ui.map.crossing.engine.AarReport
import io.legado.app.ui.map.crossing.shell.CrossingTokens

/**
 * 战后复盘卡（GOTY-35 · AAR Digest Card；只读展示层）。
 *
 * 职责：把摘要层 [AarDigest] 压好的战报行逐行铺成一张绢帛信息卡。本层不评分、不重算措辞、
 * 不接控制器运行态；战报文字逐字取自摘要层输出，分数与档位口径以评分器 / 摘要层为准。
 *
 * 适用条件：终局复盘语境下，壳层拿到一张 [AarReport]（或 null 空壳 / 旧数据缺成绩单）后挂
 * 本卡；只做展示，不回写控制器、不触发推演。颜色 / 字体 / 间距沿用 crossing 壳层既有写法
 * （[CrossingTokens] + 基线卡片同款 chrome），不另写十六进制，不包裹 MaterialTheme，与
 * crossing 既有壳层 Composable 同口径。
 *
 * 边界兜底：入参 null 时摘要层回落固定兜底文案；行列表为空时再次取摘要层 null 兜底，保证卡片
 * 不留空白态、不抛异常。
 */
@Composable
fun AarDigestCard(
    report: AarReport?,
    modifier: Modifier = Modifier,
) {
    // 摘要层为纯函数：同一报告两次摘要逐字相等；remember 只按报告缓存行列表，不在本层持运行态。
    val lines = remember(report) { AarDigest.digest(report) }
    // 兜底分支同样按报告缓存：空表回落 null 摘要文案，避免每次重组重算 digest(null)。
    val safeLines = remember(report, lines) { lines.ifEmpty { AarDigest.digest(null) } }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(Color(CrossingTokens.bgSurface).copy(alpha = 0.6f))
            .border(1.dp, Color(CrossingTokens.colorDivider), RoundedCornerShape(10.dp))
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        safeLines.forEachIndexed { index, line ->
            BasicText(
                text = line,
                style = when {
                    report == null -> TextStyle(
                        color = Color(CrossingTokens.textTertiary),
                        fontSize = 12.sp,
                        fontFamily = InkFonts.composeFamily,
                    )
                    index == 0 -> TextStyle(
                        color = Color(CrossingTokens.textPrimary),
                        fontSize = 15.sp,
                        fontFamily = InkFonts.composeTitleFamily,
                    )
                    else -> TextStyle(
                        color = Color(CrossingTokens.textSecondary),
                        fontSize = 12.sp,
                        fontFamily = InkFonts.composeFamily,
                    )
                },
            )
        }
    }
}
