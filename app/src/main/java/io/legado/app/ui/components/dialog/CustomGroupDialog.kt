package io.legado.app.ui.components.dialog

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.EasternTokens

/**
 * 自定义分组弹窗（对应旧 `dialog_custom_group.xml`）。
 *
 * 旧链路口径（ImportBookSourceDialog.alertCustomGroup 等三处复用）：
 * - 标题“添加分组”，副文“关闭替换分组 / 开启添加分组”；
 * - 开关：开 = 添加，关 = 替换；勾选态来自宿主 VM；
 * - 分组名输入框，自动补全建议来自既有分组名列表；
 * - 确定回写开关与分组名，取消关闭。
 *
 * 本组件只收纯展示状态与回调；分组名落库 / 记忆上次分组归宿主。
 */
data class CustomGroupState(
    val title: String,
    val summary: String,
    val switchOn: Boolean,
    val labelOn: String,
    val labelOff: String,
    val name: String,
    val suggestions: List<String>,
)

@Composable
fun CustomGroupDialog(
    state: CustomGroupState,
    onSwitchChange: (Boolean) -> Unit,
    onNameChange: (String) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    DialogPanel {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                BasicText(
                    state.title,
                    style = TextStyle(
                        color = ComponentTokens.textPrimary,
                        fontSize = 16.sp,
                        fontFamily = FontFamily.Serif,
                    ),
                )
                BasicText(
                    state.summary,
                    style = TextStyle(
                        color = ComponentTokens.textSecondary,
                        fontSize = 12.sp,
                        fontFamily = FontFamily.SansSerif,
                    ),
                )
            }
            DialogSwitch(
                on = state.switchOn,
                labelOn = state.labelOn,
                labelOff = state.labelOff,
                onToggle = onSwitchChange,
            )
        }

        DialogTextField(
            hint = "Group name",
            value = state.name,
            onValueChange = onNameChange,
            singleLine = true,
        )

        if (state.suggestions.isNotEmpty()) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                state.suggestions.take(5).forEach { suggestion ->
                    BasicText(
                        suggestion,
                        style = TextStyle(
                            color = ComponentTokens.textTertiary,
                            fontSize = 12.sp,
                            fontFamily = FontFamily.SansSerif,
                        ),
                    )
                }
            }
        }

        DialogFooter(
            primaryLabel = "OK",
            onPrimary = onConfirm,
            secondaryLabel = "Cancel",
            onSecondary = onDismiss,
        )
    }
}

/** 自绘开关：暖金轨道 + 墨色滑块，文案 On / Off 随态切换。 */
@Composable
private fun DialogSwitch(
    on: Boolean,
    labelOn: String,
    labelOff: String,
    onToggle: (Boolean) -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.clickableNoRipple { onToggle(!on) },
    ) {
        BasicText(
            if (on) labelOn else labelOff,
            style = TextStyle(
                color = ComponentTokens.textSecondary,
                fontSize = 12.sp,
                fontFamily = FontFamily.SansSerif,
            ),
        )
        Box(
            Modifier
                .size(width = 44.dp, height = 24.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(if (on) ComponentTokens.brandGold else ComponentTokens.bgSurface)
                .border(1.dp, EasternTokens.goldStroke, RoundedCornerShape(12.dp)),
            contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart,
        ) {
            Box(
                Modifier
                    .padding(2.dp)
                    .size(20.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(ComponentTokens.bgPage),
            )
        }
    }
}
