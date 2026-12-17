package io.legado.app.ui.components.viewlayer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.EasternTokens
import io.legado.app.ui.components.rememberInkGesture

/**
 * 视频选集 / 倍速弹窗族 · 归并自旧布局：
 *  - `switch_episode_video_dialog`：选集列表；
 *  - `switch_speed_video_dialog`：倍速列表；
 *  - `switch_video_dialog_item`：列表条目（并入本组件行槽，等价 [ChipRow] 口径）。
 *
 * 旧 gsyVideo 宿主仍以 AndroidView 包裹播放器外壳；本组件只承接弹窗内的列表编排，
 * 形参为选项状态 + 选中回调，不持有播放器实例。
 */

/** 选项行状态：[label] 文案；[selected] 当前命中档。 */
data class ChoiceOption(
    val label: String,
    val selected: Boolean = false,
)

/**
 * 单选列表面板（选集 / 倍速共用）。
 *
 * @param title 面板标题（选集 / 倍速）。
 * @param options 选项状态列表。
 * @param onPick 选中下标回调。
 * @param onDismiss 遮罩关闭回调。
 */
@Composable
fun InkChoiceListSheet(
    title: String,
    options: List<ChoiceOption>,
    onPick: (Int) -> Unit,
    modifier: Modifier = Modifier,
    onDismiss: () -> Unit = {},
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(EasternTokens.ink.copy(alpha = 0.5f))
            .padding(12.dp),
    ) {
        BasicText(
            text = title,
            style = TextStyle(
                color = EasternTokens.paper.copy(alpha = 0.7f),
                fontSize = 13.sp,
                fontFamily = InkFonts.composeSansFamily,
            ),
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
        )
        options.forEachIndexed { index, option ->
            val gesture = rememberInkGesture(enabled = true, onClick = { onPick(index) })
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(ComponentTokens.buttonRadius))
                    .then(gesture.gestureModifier)
                    .padding(horizontal = 15.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                BasicText(
                    text = option.label,
                    style = TextStyle(
                        color = if (option.selected) ComponentTokens.brandGold else EasternTokens.paper,
                        fontSize = 15.sp,
                        fontFamily = InkFonts.composeFamily,
                    ),
                )
                if (option.selected) {
                    BasicText(
                        text = "✓",
                        style = TextStyle(color = ComponentTokens.brandGold, fontSize = 14.sp),
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            val dismissGesture = rememberInkGesture(enabled = true, onClick = onDismiss)
            BasicText(
                text = "关闭",
                style = TextStyle(
                    color = EasternTokens.paper.copy(alpha = 0.6f),
                    fontSize = 13.sp,
                    fontFamily = InkFonts.composeSansFamily,
                ),
                modifier = Modifier
                    .clip(RoundedCornerShape(ComponentTokens.buttonRadius))
                    .then(dismissGesture.gestureModifier)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
    }
}
