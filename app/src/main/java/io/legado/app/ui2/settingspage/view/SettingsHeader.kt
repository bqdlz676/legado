package io.legado.app.ui2.settingspage.view

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.EasternTokens
import io.legado.app.ui2.settingspage.skeleton.SettingsMotion

/**
 * 设置页顶栏（落文语言）：检索输入框 + 未保存改动时浮现的保存按钮。
 *
 * 状态与点击后果：
 *  - [query] 受控于上层，输入经 [onQuery] 上交；空关键词的检索分流在搜索层，本件不判空。
 *  - [dirty] 为 true 时保存按钮以弹簧缩放浮现，暖金细描边；点按 [onSave] 提交草稿，
 *    保存失败走错误态并保留草稿。dirty 为 false 时按钮收回到零尺寸，不占位。
 */
@Composable
fun SettingsHeader(
    query: String,
    onQuery: (String) -> Unit,
    dirty: Boolean,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = ComponentTokens.spaceMd, vertical = ComponentTokens.spaceSm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ComponentTokens.spaceSm),
    ) {
        Box(
            Modifier
                .weight(1f)
                .background(ComponentTokens.bgSurface, RoundedCornerShape(ComponentTokens.buttonRadius))
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            BasicTextField(
                value = query,
                onValueChange = onQuery,
                textStyle = TextStyle(
                    color = ComponentTokens.textPrimary,
                    fontSize = 14.sp,
                ),
                modifier = Modifier.fillMaxWidth(),
                decorationBox = { innerTextField ->
                    Box {
                        if (query.isEmpty()) {
                            BasicText(
                                text = "搜索设置",
                                style = TextStyle(
                                    color = ComponentTokens.textTertiary,
                                    fontSize = 14.sp,
                                ),
                            )
                        }
                        innerTextField()
                    }
                },
            )
        }
        SaveButton(dirty = dirty, onSave = onSave)
    }
}

@Composable
private fun SaveButton(dirty: Boolean, onSave: () -> Unit) {
    val scale by animateFloatAsState(
        targetValue = if (dirty) 1f else 0f,
        animationSpec = SettingsMotion.saveBounce(),
        label = "setting-save-bounce",
    )
    if (scale <= 0.01f) return
    Box(
        Modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .border(1.dp, EasternTokens.goldStroke, RoundedCornerShape(ComponentTokens.buttonRadius))
            .background(ComponentTokens.bgSurface, RoundedCornerShape(ComponentTokens.buttonRadius))
            .clickable(onClick = onSave),
    ) {
        BasicText(
            text = "保存",
            style = TextStyle(
                color = ComponentTokens.textPrimary,
                fontSize = 14.sp,
            ),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
        )
    }
}
