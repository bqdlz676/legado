package io.legado.app.ui.book.read.ink

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.components.InkHalfSheet

/**
 * 阅读壳「更多」菜单半屏（条目列表）。
 *
 * 复用壳内既有 [InkHalfSheet] 半屏容器（遮罩 / 金杠 / 圆角 / 弹簧动效单源在组件库），
 * 不新造一套弹层体系。条目：
 *  - 内容编辑：既有承接件 [InkContentEditSheet]（B31）；
 *  - 正文样式：样式滑杆面板 [io.legado.app.ui.book.read.config.ReadStyleConfigPanel]。
 *
 * 本件只做条目陈列与跳转回调，不读 / 写阅读进度、字号、主题等状态；条目点击后由宿主
 * Activity 收口菜单开合并拉起对应面板。文案跟随底栏既有中文常量写法（见 [InkBottomBar]）。
 *
 * @param visible 菜单在场态；false 时不组合遮罩与条目。
 * @param onDismiss 遮罩 / 返回 / 下拉关闭请求。
 * @param onOpenContentEdit 点击「内容编辑」。
 * @param onOpenStyle 点击「正文样式」。
 * @param onOpenShareCard 点击「分享书摘」：摘当前页文字做卡片（原文为空时由宿主不弹层）。
 * @param onAddBookmark 点击「加书签」：以字符偏移落一条书签（同处重复点按由宿主判重）。
 */
@Composable
fun InkMoreMenuSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    onOpenContentEdit: () -> Unit,
    onOpenStyle: () -> Unit,
    onOpenShareCard: () -> Unit,
    onAddBookmark: () -> Unit,
) {
    if (!visible) return

    // 返回键层级裁决：菜单在场先关菜单，不落到 Activity 退出阅读（与 InkContentEditSheet 同口径）。
    BackHandler(enabled = visible) { onDismiss() }

    InkHalfSheet(
        visible = visible,
        onDismiss = onDismiss,
        dialog = true,
        content = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                // 菜单行间距 8dp：间距下限 8dp（原 4dp 低于下限）；行高本身由 MenuRow 内边距给，改 8dp 不再挤。
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                MenuRow(label = "内容编辑", onClick = onOpenContentEdit)
                MenuRow(label = "正文样式", onClick = onOpenStyle)
                MenuRow(label = "加书签", onClick = onAddBookmark)
                MenuRow(label = "分享书摘", onClick = onOpenShareCard)
            }
        },
    )
}

/** 菜单条目行：墨触基类 [InkIconButton] 全宽铺满，文案口径同底栏 BarAction。 */
@Composable
private fun MenuRow(label: String, onClick: () -> Unit) {
    InkIconButton(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                fontFamily = InkFonts.composeFamily,
                fontSize = 15.sp,
                color = InkTokens.textPrimary,
            ),
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 10.dp),
        )
    }
}
