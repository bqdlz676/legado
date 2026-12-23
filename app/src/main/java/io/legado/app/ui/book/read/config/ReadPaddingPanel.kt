package io.legado.app.ui.book.read.config

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.dialog.DialogCheckRow
import io.legado.app.ui.components.dialog.DialogPanel
import io.legado.app.ui.components.dialog.DialogSliderRow

/**
 * 阅读边距面板（对应旧 `dialog_read_padding.xml`，阅读样式族）。
 *
 * 旧链路口径（PaddingConfigDialog.kt）：页头 / 正文 / 页脚三段切换；上 / 下滑杆 max 400，
 * 左 / 右滑杆 max 100；左右锁定、上下锁定两开关；右上恢复默认。边距实体、联动逻辑与落库归宿主。
 *
 * 视觉：磨砂毛玻璃底 + 暖金描边复用 [DialogPanel]；滑杆松手走组件库对话弹簧回弹。
 * 本组件只收纯展示状态与回调 lambda，不持 Context / VM / SP / DAO / 位图。
 */

/** 边距区域枚举（对齐旧 Region）。 */
enum class PaddingRegion(val label: String) {
    HEADER("Header"),
    BODY("Body"),
    FOOTER("Footer"),
}

/** 面板快照。 */
data class ReadPaddingState(
    val region: PaddingRegion,
    val top: Int,
    val bottom: Int,
    val left: Int,
    val right: Int,
    val lockLR: Boolean,
    val lockTB: Boolean,
)

/**
 * @param state 面板快照。
 * @param onRegion 切换边距区域。
 * @param onTop 上边距变化。
 * @param onBottom 下边距变化。
 * @param onLeft 左边距变化。
 * @param onRight 右边距变化。
 * @param onLockLR 左右锁定变化。
 * @param onLockTB 上下锁定变化。
 * @param onReset 恢复默认边距。
 */
@Composable
fun ReadPaddingPanel(
    state: ReadPaddingState,
    onRegion: (PaddingRegion) -> Unit,
    onTop: (Int) -> Unit,
    onBottom: (Int) -> Unit,
    onLeft: (Int) -> Unit,
    onRight: (Int) -> Unit,
    onLockLR: (Boolean) -> Unit,
    onLockTB: (Boolean) -> Unit,
    onReset: () -> Unit,
) {
    DialogPanel {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PaddingRegion.entries.forEach { region ->
                RegionTab(
                    label = region.label,
                    selected = state.region == region,
                    onClick = { onRegion(region) },
                    modifier = Modifier.weight(1f),
                )
            }
            RegionTab(label = "Reset", selected = false, onClick = onReset)
        }

        DialogSliderRow(
            title = "Top",
            value = state.top,
            max = 400,
            onValueChange = onTop,
        )
        DialogSliderRow(
            title = "Bottom",
            value = state.bottom,
            max = 400,
            onValueChange = onBottom,
        )
        DialogSliderRow(
            title = "Left",
            value = state.left,
            max = 100,
            onValueChange = onLeft,
        )
        DialogSliderRow(
            title = "Right",
            value = state.right,
            max = 100,
            onValueChange = onRight,
        )

        DialogCheckRow(
            label = "Lock left / right padding",
            checked = state.lockLR,
            onCheckedChange = onLockLR,
        )
        DialogCheckRow(
            label = "Lock top / bottom padding",
            checked = state.lockTB,
            onCheckedChange = onLockTB,
        )
    }
}

@Composable
private fun RegionTab(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(ComponentTokens.bubbleRadius))
            .background(
                if (selected) ComponentTokens.brandGold.copy(alpha = 0.16f)
                else ComponentTokens.bgSurface,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        androidx.compose.foundation.text.BasicText(
            label,
            style = TextStyle(
                color = if (selected) ComponentTokens.textAccent else ComponentTokens.textPrimary,
                fontSize = 13.sp,
                fontFamily = InkFonts.composeSansFamily,
            ),
        )
    }
}
