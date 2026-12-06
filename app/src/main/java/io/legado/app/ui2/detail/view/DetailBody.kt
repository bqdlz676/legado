package io.legado.app.ui2.detail.view

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui2.detail.state.BookDetail
import io.legado.app.ui2.skin.compose.LocalSkin

/**
 * 书籍正文区：在「就绪」态渲染简介折叠块与标签 chips。
 *
 * - 简介默认折叠为三行；点「展开全文」放开全文，再点「收起」回到三行；
 *   简介空白时回落兜底文案，不留空段落。
 * - 标签 chips 全部自绘（纸面 + 描金细边 + 文字），不使用 material 芯片组件；
 *   标签列表为空时不渲染标签行，不留空白槽位。
 * - 本区块不派发业务动作；展开 / 收起为纯本地 UI 状态。
 */
@Composable
fun DetailBody(detail: BookDetail, modifier: Modifier = Modifier) {
    val spec = LocalSkin.current
    var expanded by remember { mutableStateOf(false) }
    val intro = detail.intro.ifBlank { "暂无简介。" }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            BasicText(
                text = intro,
                style = TextStyle(
                    color = Color(spec.palette.textPrimary),
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                ),
                maxLines = if (expanded) Int.MAX_VALUE else 3,
            )
            BasicText(
                text = if (expanded) "收起" else "展开全文",
                style = TextStyle(color = Color(spec.palette.gold1), fontSize = 12.sp),
                modifier = Modifier
                    .clickable { expanded = !expanded }
                    .padding(vertical = 2.dp),
            )
        }

        if (detail.tags.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                detail.tags.forEach { tag ->
                    if (tag.isBlank()) return@forEach
                    TagChip(tag.trim())
                }
            }
        }
    }
}

/** 标签 chip：浮起纸面 + 描金细边，文字取 textTertiary；纯展示，不可点。 */
@Composable
private fun TagChip(label: String) {
    val spec = LocalSkin.current
    Box(
        Modifier
            .background(Color(spec.palette.paperRaised), RoundedCornerShape(6.dp))
            .border(1.dp, Color(spec.palette.strokeHairline), RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp),
    ) {
        BasicText(
            text = label,
            style = TextStyle(color = Color(spec.palette.textTertiary), fontSize = 12.sp),
        )
    }
}
