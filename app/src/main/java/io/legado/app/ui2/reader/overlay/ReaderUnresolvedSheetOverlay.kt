package io.legado.app.ui2.reader.overlay

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.UnresolvedSheetSectionList
import io.legado.app.ui.book.read.ink.buildUnresolvedSections
import io.legado.app.ui.book.read.ink.unresolvedBadgeText
import io.legado.app.ui.book.read.page.ReaderDetailRequest
import io.legado.app.ui.components.HalfSheetFallback
import io.legado.app.ui2.skin.compose.LocalSkin

/**
 * 新皮待考档案卡 Sheet 覆盖层（第四片 P0）。
 *
 * 分区装配与渲染复用老皮既有件：[buildUnresolvedSections]（缺口 / 已试源 / 候选源 / 留痕 /
 * 备注 / 行动条固定顺序）、[unresolvedBadgeText]（终态角标）、[UnresolvedSheetSectionList]（分区列表）。
 * 本层只做新皮纸面壳与开合；不新造分区模型，不写台账 / 不回填候选。
 *
 * 能力口径对齐老皮：阅读 Sheet 只做档案卡查看；认领 / 采纳走既有悬赏出站箱链路，不在本层加一键采纳。
 */
@Composable
fun ReaderUnresolvedSheetOverlay(
    request: ReaderDetailRequest,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spec = LocalSkin.current
    val sections = buildUnresolvedSections(request)
    val badge = unresolvedBadgeText(request)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(spec.palette.scrim))
            .clickable(onClick = onClose),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(spec.palette.paperBase))
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .align(Alignment.BottomCenter),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    BasicText(
                        text = request.token,
                        style = TextStyle(
                            color = Color(spec.palette.textPrimary),
                            fontSize = 18.sp,
                        ),
                    )
                    if (!badge.isNullOrBlank()) {
                        BasicText(
                            text = badge,
                            style = TextStyle(
                                color = Color(spec.palette.textSecondary),
                                fontSize = 12.sp,
                            ),
                        )
                    }
                }
                BasicText(
                    text = "关闭",
                    style = TextStyle(color = Color(spec.palette.textSecondary)),
                    modifier = Modifier.clickable(onClick = onClose),
                )
            }

            if (sections.isEmpty()) {
                BasicText(
                    text = HalfSheetFallback.MISSING_TEXT,
                    style = TextStyle(
                        color = Color(spec.palette.textTertiary),
                        fontSize = 14.sp,
                    ),
                )
            } else {
                UnresolvedSheetSectionList(sections)
            }
        }
    }
}
