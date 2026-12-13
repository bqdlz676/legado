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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui2.settingspage.skeleton.SettingsMotion
import io.legado.app.ui2.skin.compose.LocalSkin

/**
 * 设置页顶栏（落文语言）：检索输入框 + 未保存改动时浮现的保存按钮。
 *
 * 状态与点击后果：
 *  - [query] 受控于上层，输入经 [onQuery] 上交；空关键词的检索分流在搜索层，本件不判空。
 *  - [dirty] 为 true 时保存按钮以弹簧缩放浮现，暖金细描边；点按 [onSave] 提交草稿，
 *    保存失败走错误态并保留草稿。dirty 为 false 时按钮收回到零尺寸，不占位。
 *  - 取色只走当前皮肤 `LocalSkin.current.palette`；旧 EasternTokens 描边色改取 strokeHairline 色槽。
 */
@Composable
fun SettingsHeader(
    query: String,
    onQuery: (String) -> Unit,
    dirty: Boolean,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // 皮肤色槽组合期读一次：LocalSkin.current 不进普通 getter / Modifier 工厂 / 类方法。
    val spec = LocalSkin.current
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
                .background(Color(spec.palette.paperRaised), RoundedCornerShape(ComponentTokens.buttonRadius))
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            BasicTextField(
                value = query,
                onValueChange = onQuery,
                textStyle = TextStyle(
                    color = Color(spec.palette.textPrimary),
                    fontSize = 14.sp,
                ),
                modifier = Modifier.fillMaxWidth(),
                decorationBox = { innerTextField ->
                    Box {
                        if (query.isEmpty()) {
                            BasicText(
                                text = "搜索设置",
                                style = TextStyle(
                                    color = Color(spec.palette.textTertiary),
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
    // 组合期取皮肤色槽：描边 / 底色 / 字色均来自当前皮肤，不挂 ripple。
    val spec = LocalSkin.current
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
            // 细描边取 strokeHairline（金阶细线），不抄旧 EasternTokens.goldStroke 的派生 alpha。
            .border(1.dp, Color(spec.palette.strokeHairline), RoundedCornerShape(ComponentTokens.buttonRadius))
            .background(Color(spec.palette.paperRaised), RoundedCornerShape(ComponentTokens.buttonRadius))
            .clickable(onClick = onSave),
    ) {
        BasicText(
            text = "保存",
            style = TextStyle(
                color = Color(spec.palette.textPrimary),
                fontSize = 14.sp,
            ),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
        )
    }
}
