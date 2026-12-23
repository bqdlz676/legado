package io.legado.app.ui.credits

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 出处页版式 token。
 * 颜色一律复用 [io.legado.app.ui.components.ComponentTokens]；间距 / 字号在此收口为具名常量，
 * 不在布局里散落内联 dp / sp 数值。
 */
internal object DataCreditsTokens {

    /** 页面左右与上下留白。 */
    val pagePadding: Dp = 20.dp

    /** 卡片之间纵向间隔。 */
    val cardGap: Dp = 12.dp

    /** 卡片内边距。 */
    val cardPadding: Dp = 16.dp

    /** 卡片内标题 ↔ 正文间隔。 */
    val titleGap: Dp = 8.dp

    /** 正文行之间纵向间隔。 */
    val rowGap: Dp = 6.dp

    /** 条目来源名字号。 */
    val sourceSize: TextUnit = 15.sp

    /** 许可口径字号。 */
    val noteSize: TextUnit = 13.sp

    /** 资产路径字号。 */
    val assetSize: TextUnit = 12.sp
}
