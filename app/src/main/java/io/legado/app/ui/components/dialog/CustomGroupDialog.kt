package io.legado.app.ui.components.dialog

import io.legado.app.R

import androidx.compose.ui.res.stringResource

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui2.skin.compose.LocalSkin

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
                        fontFamily = InkFonts.composeTitleFamily,
                    ),
                )
                BasicText(
                    state.summary,
                    style = TextStyle(
                        color = ComponentTokens.textSecondary,
                        fontSize = 12.sp,
                        fontFamily = InkFonts.composeSansFamily,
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
            hint = stringResource(R.string.group_name),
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
                            fontFamily = InkFonts.composeSansFamily,
                        ),
                    )
                }
            }
        }

        DialogFooter(
            primaryLabel = stringResource(R.string.ok),
            onPrimary = onConfirm,
            secondaryLabel = stringResource(R.string.cancel),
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
    // 为什么在这里读 LocalSkin：开关轨道发丝描边要随当前皮肤色板切换；LocalSkin.current 只允许在 @Composable 组合期求值，本函数即组合期作用域，不进普通 getter / 方法。
    val spec = LocalSkin.current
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
                fontFamily = InkFonts.composeSansFamily,
            ),
        )
        Box(
            Modifier
                .size(width = 44.dp, height = 24.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(if (on) ComponentTokens.brandGold else ComponentTokens.bgSurface)
                // 为什么换 strokeHairline：旧 EasternTokens.goldStroke 是旧体系金 45% 描边，落文契约开关发丝线走当前皮肤 strokeHairline 槽；1dp 线宽与 12dp 圆角原样保留。
                .border(1.dp, Color(spec.palette.strokeHairline), RoundedCornerShape(12.dp)),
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
