package io.legado.app.ui.book.manga

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.FrostPanel
import io.legado.app.ui.components.InkHalfSheet
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.book.read.ink.InkIconButton
import io.legado.app.ui2.skin.compose.LocalSkin

/**
 * 漫画阅读壳「更多」半屏条目契约。
 *
 * @param id 旧 `book_manga.xml` 菜单项 id（`R.id.menu_*`），回传宿主既有菜单分发链路。
 * @param labelRes 条目文案字符串资源。
 * @param checked 开关项当前态；null 表示非开关项（动作类）。
 */
internal data class MangaOption(
    val id: Int,
    @StringRes val labelRes: Int,
    val checked: Boolean? = null,
)

/**
 * 漫画「更多」菜单半屏。
 *
 * 复用组件库 [InkHalfSheet] 半屏容器与 [FrostPanel] 磨砂面板（遮罩 / 金杠 / 圆角 / 弹簧动效
 * 单源在组件库），不另造弹层体系；条目墨触基类走 [InkIconButton]，文案 / 取色口径同阅读壳底栏。
 * 本件只陈列条目并回传 id，不读 / 写阅读进度、字号、主题等状态；业务动作由宿主 Activity 收口。
 *
 * @param visible 菜单在场态；false 时不组合遮罩与条目。
 * @param options 可见条目列表（宿主按旧 `upMenu()` 可见性规则筛好）。
 * @param onDismiss 遮罩 / 返回 / 下拉关闭请求。
 * @param onOption 条目点击，回传旧菜单项 id。
 */
// 内部件：参数类型 MangaOption 为 internal，函数可见性必须同步收窄到 internal，
// 否则 Kotlin 报「public 函数暴露 internal 参数类型」。
@Composable
internal fun MangaMoreMenuSheet(
    visible: Boolean,
    options: List<MangaOption>,
    onDismiss: () -> Unit,
    onOption: (Int) -> Unit,
) {
    InkHalfSheet(
        visible = visible,
        onDismiss = onDismiss,
        dialog = true,
        content = {
            FrostPanel(shape = RoundedCornerShape(ComponentTokens.sheetRadius)) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(ComponentTokens.spaceMd),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    options.forEach { option ->
                        MangaOptionRow(option, onClick = { onOption(option.id) })
                    }
                }
            }
        },
    )
}

/** 条目行：全宽墨触铺满；开关项尾部挂暖金圆点表勾选态，动作项不渲染尾标。 */
@Composable
private fun MangaOptionRow(option: MangaOption, onClick: () -> Unit) {
    val context = LocalContext.current
    val palette = LocalSkin.current.palette
    InkIconButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
    ) {
        BasicText(
            text = context.getString(option.labelRes),
            style = TextStyle(
                color = Color(palette.textSecondary),
                fontSize = 15.sp,
                fontFamily = InkFonts.composeFamily,
            ),
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 4.dp, vertical = 10.dp),
        )
        if (option.checked == true) {
            Box(
                Modifier
                    .size(10.dp)
                    .clip(RoundedCornerShape(ComponentTokens.pillRadius))
                    .background(ComponentTokens.brandGold),
            )
        }
    }
}
