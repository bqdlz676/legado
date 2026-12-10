package io.legado.app.ui.book.read.view

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import io.legado.app.R
import io.legado.app.ui.book.read.host.Mode
import io.legado.app.ui.book.read.host.PageModeAction
import io.legado.app.ui.book.read.host.PageModeState

/**
 * FU-110 分页模式切换控件（竖 / 横）视觉层。
 *
 * 只渲染宿主 [PageModeState]，动作只回抛 [PageModeAction.Switch]；三态落点：
 *  - 书未打开（DISABLED）：控件禁用灰态；
 *  - 换算中（SKELETON）：上一帧骨架占位；
 *  - 换算失败（FAILURE）：章节开头提示 + 失败原因 toast 文案。
 *
 * 排布决策全部由 [PageModeVisualPlan] 纯函数给出，本文件只做 Compose 接线。
 */
@Composable
fun PageModeView(
    state: PageModeState,
    converting: Boolean,
    onAction: (PageModeAction) -> Unit,
    modifier: Modifier = Modifier
) {
    val plan = remember(state, converting) { PageModeVisualPlan.plan(state, converting) }
    val context = LocalContext.current

    val surface = Color(ContextCompat.getColor(context, R.color.ink_bg_surface))
    val primary = Color(ContextCompat.getColor(context, R.color.ink_text_primary))
    val tertiary = Color(ContextCompat.getColor(context, R.color.ink_text_tertiary))
    val accent = Color(ContextCompat.getColor(context, R.color.ink_text_accent))

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        when (plan.render) {
            PageModeRender.DISABLED -> {
                ModeButton(
                    label = plan.verticalLabel,
                    active = false,
                    enabled = false,
                    tint = tertiary,
                    surface = surface,
                    onClick = {}
                )
                ModeButton(
                    label = plan.horizontalLabel,
                    active = false,
                    enabled = false,
                    tint = tertiary,
                    surface = surface,
                    onClick = {}
                )
            }

            PageModeRender.SKELETON -> {
                repeat(plan.skeletonSlots) {
                    Box(
                        modifier = Modifier
                            .height(34.dp)
                            .width(96.dp)
                            .background(surface, RoundedCornerShape(8.dp))
                    )
                }
            }

            PageModeRender.FAILURE -> {
                BasicText(
                    text = plan.bannerText,
                    style = TextStyle(color = primary, fontSize = 13.sp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                BasicText(
                    text = plan.toastText ?: "",
                    style = TextStyle(color = tertiary, fontSize = 12.sp)
                )
            }

            PageModeRender.READY -> {
                ModeButton(
                    label = plan.verticalLabel,
                    active = plan.activeMode == Mode.Vertical,
                    enabled = plan.enabled,
                    tint = if (plan.activeMode == Mode.Vertical) accent else primary,
                    surface = surface,
                    onClick = { onAction(PageModeAction.Switch(Mode.Vertical)) }
                )
                ModeButton(
                    label = plan.horizontalLabel,
                    active = plan.activeMode == Mode.Horizontal,
                    enabled = plan.enabled,
                    tint = if (plan.activeMode == Mode.Horizontal) accent else primary,
                    surface = surface,
                    onClick = { onAction(PageModeAction.Switch(Mode.Horizontal)) }
                )
            }
        }
    }
}

@Composable
private fun ModeButton(
    label: String,
    active: Boolean,
    enabled: Boolean,
    tint: Color,
    surface: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .height(34.dp)
            .background(
                color = surface,
                shape = RoundedCornerShape(8.dp)
            )
            .clickable(enabled = enabled, onClick = onClick)
            .alpha(if (enabled) 1f else 0.5f)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        BasicText(
            text = label,
            style = TextStyle(color = tint, fontSize = 13.sp)
        )
    }
}
