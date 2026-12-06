package io.legado.app.ui2.importpage.view

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.weight
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui2.skin.compose.LocalSkin
import io.legado.app.ui2.skin.modifier.frostedGlass

/**
 * 导入来源四入口卡：本地文件 / 文件夹 / 网络链接 / 剪贴板，2×2 自绘网格。
 *
 * 每张卡只回传对应点击回调，不持有选取态；真正拉起选择器 / 读剪贴板归接线层。
 * 卡面走磨砂毛玻璃，标题取主墨色，副提示取次墨色；颜色全部取自皮肤色板，不硬编码。
 */
@Composable
fun ImportSourceCards(
    onPickFile: () -> Unit,
    onPickFolder: () -> Unit,
    onPasteLink: () -> Unit,
    onClipboard: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SourceCard("本地文件", "选取单个 txt / 电子书", onPickFile, Modifier.weight(1f))
            SourceCard("文件夹", "批量收录目录内书籍", onPickFolder, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SourceCard("网络链接", "粘贴书源章节或目录链接", onPasteLink, Modifier.weight(1f))
            SourceCard("剪贴板", "读取已复制的文本片段", onClipboard, Modifier.weight(1f))
        }
    }
}

/** 单张入口卡：磨砂底 + 标题 + 副提示，整卡可点。 */
@Composable
private fun SourceCard(
    title: String,
    hint: String,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val spec = LocalSkin.current
    Column(
        modifier
            .frostedGlass(spec)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        BasicText(
            text = title,
            style = TextStyle(
                color = Color(spec.palette.textPrimary),
                fontSize = 16.sp * spec.type.scale,
                fontWeight = FontWeight(spec.type.displayWeight),
            ),
        )
        BasicText(
            text = hint,
            style = TextStyle(
                color = Color(spec.palette.textSecondary),
                fontSize = 12.sp * spec.type.scale,
            ),
        )
    }
}
