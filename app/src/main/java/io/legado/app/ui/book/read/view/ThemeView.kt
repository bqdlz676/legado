package io.legado.app.ui.book.read.view

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import io.legado.app.R
import io.legado.app.ui.book.read.host.ThemeHost2Action
import io.legado.app.ui.book.read.host.ThemeHost2State

/**
 * FU-259 四主题切换面板视觉层（纸白 / 墨玉 / 暖金 / 夜青）。
 *
 * 只渲染宿主 [ThemeHost2State]，动作只回抛 [ThemeHost2Action.Switch]。色值由宿主解析器
 * 从 `colors_ink.xml` 既有资源取，本层不新造裸色号；容器背景 / 前景 / 强调三色直接取
 * 状态快照 ARGB。切换只重绘不重建：内容以 [ThemePanelPlan.stableKey] 为节点 key，
 * 主题 id 不变则复用同一组 Compose 节点。
 *
 * 三态落点：
 *  - 无数据（DISABLED）：空骨架；
 *  - 解析中（SKELETON）：骨架占位，不触碰上一主题色值；
 *  - 失败（FAILURE）：原因提示，上一主题保留。
 */
@Composable
fun ThemeView(
    state: ThemeHost2State,
    resolving: Boolean,
    onAction: (ThemeHost2Action) -> Unit,
    modifier: Modifier = Modifier
) {
    val plan = remember(state, resolving) { ThemeVisualPlan.plan(state, resolving) }
    val context = LocalContext.current
    val divider = Color(ContextCompat.getColor(context, R.color.ink_divider))

    val bg = Color(state.bgArgb.toInt())
    val fg = Color(state.fgArgb.toInt())
    val accent = Color(state.accentArgb.toInt())

    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(bg)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        when (plan.render) {
            ThemeRender.DISABLED -> {
                repeat(ThemeVisualPlan.KINDS.size) {
                    Box(
                        modifier = Modifier
                            .height(32.dp)
                            .width(64.dp)
                            .background(divider, RoundedCornerShape(8.dp))
                    )
                }
            }

            ThemeRender.SKELETON -> {
                repeat(plan.chips.size) {
                    Box(
                        modifier = Modifier
                            .height(32.dp)
                            .width(64.dp)
                            .background(divider, RoundedCornerShape(8.dp))
                    )
                }
            }

            ThemeRender.FAILURE -> {
                BasicText(
                    text = plan.errorText ?: "",
                    style = TextStyle(color = fg, fontSize = 12.sp)
                )
            }

            ThemeRender.READY -> key(plan.stableKey) {
                plan.chips.forEach { chip ->
                    Box(
                        modifier = Modifier
                            .clickable { onAction(ThemeHost2Action.Switch(chip.id)) }
                            .background(
                                if (chip.active) accent else divider,
                                RoundedCornerShape(8.dp)
                            )
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        BasicText(
                            text = chip.name,
                            style = TextStyle(
                                color = if (chip.active) bg else fg,
                                fontSize = 13.sp
                            )
                        )
                    }
                }
            }
        }
    }
}
