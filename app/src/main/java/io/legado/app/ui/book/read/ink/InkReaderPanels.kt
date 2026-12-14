package io.legado.app.ui.book.read.ink

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.R
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkHalfSheet

/**
 * 阅读壳 · 翻页方式选择半屏（本单壳层件）。
 *
 * 枚举与五档口径复用既有 [InkPageAnim]（覆盖 / 滑动 / 仿真 / 滚动 / 无动画），不新增
 * 旧实现不存在的第六种动画；选中码回传宿主，由宿主走既有 `Book.setPageAnim` +
 * `readView.upPageAnim()` 装配保留件 PageDelegate。本件不碰引擎内部，不持 Activity 引用。
 *
 * @param visible 面板在场态；false 时不组合遮罩与条目。
 * @param currentCode 当前翻页动画码（对齐 [InkPageAnim.code]）。
 * @param onDismiss 遮罩 / 返回 / 下拉关闭请求。
 * @param onSelect 选中某一档，回传动画码；宿主落盘并重装配翻页委托。
 */
@Composable
fun InkPageTurnSheet(
    visible: Boolean,
    currentCode: Int,
    onDismiss: () -> Unit,
    onSelect: (Int) -> Unit,
) {
    if (!visible) return

    // 返回键层级裁决：面板在场先关面板，不落到 Activity 退出阅读（与既有半屏同口径）。
    BackHandler(enabled = visible) { onDismiss() }

    val context = LocalContext.current
    InkHalfSheet(
        visible = visible,
        onDismiss = onDismiss,
        title = context.getString(R.string.page_anim),
        dialog = true,
        content = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                InkPageAnim.entries.forEach { anim ->
                    val selected = anim.code == currentCode
                    PageTurnRow(
                        label = pageAnimLabel(anim.code, context),
                        selected = selected,
                        onClick = { onSelect(anim.code) },
                    )
                }
            }
        },
    )
}

/** 单档行：条目文案 + 选中朱砂勾；墨触基类 [InkIconButton] 全宽铺满。 */
@Composable
private fun PageTurnRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    InkIconButton(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
    ) {
        BasicText(
            text = if (selected) "✓ $label" else label,
            style = TextStyle(
                fontFamily = InkFonts.composeFamily,
                fontSize = 15.sp,
                color = if (selected) ComponentTokens.textAccent else ComponentTokens.textPrimary,
            ),
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 10.dp),
        )
    }
}

/** 动画码 → 中文文案；未收录码回落「无动画」，与 [InkPageAnim.fromCode] 兜底口径一致。 */
private fun pageAnimLabel(code: Int, context: Context): String = when (InkPageAnim.fromCode(code)) {
    InkPageAnim.Cover -> context.getString(R.string.page_anim_cover)
    InkPageAnim.Slide -> context.getString(R.string.page_anim_slide)
    InkPageAnim.Simulation -> context.getString(R.string.page_anim_simulation)
    InkPageAnim.Scroll -> context.getString(R.string.page_anim_scroll)
    InkPageAnim.None -> context.getString(R.string.page_anim_none)
}
