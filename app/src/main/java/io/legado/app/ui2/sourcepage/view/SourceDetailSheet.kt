package io.legado.app.ui2.sourcepage.view

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui2.skin.compose.LocalSkin
import io.legado.app.ui2.sourcepage.skeleton.SourceMotion
import io.legado.app.ui2.sourcepage.state.SourceItemUi

/**
 * 书源详情底部抽屉：规则项清单 + 最近检查时间 + 启用开关 +「测试」按钮。
 * 抽屉升起 / 回落动效走 [SourceMotion]；遮罩点击或关闭出口回调 [onDismiss]。
 *
 * - [source] 为 null 时抽屉关闭，退场动画由 [AnimatedVisibility] 接管；
 * - [ruleItems] 为该源已解析出的规则名清单，可能为空（尚未解析），空清单不画占位行；
 * - 启用开关切换回调 [onToggle]；「测试」按钮回调 [onTest]，由上层发起联网探活。
 */
@Composable
fun SourceDetailSheet(
    source: SourceItemUi?,
    ruleItems: List<String>,
    nowMs: Long,
    onToggle: (SourceItemUi, Boolean) -> Unit,
    onTest: (SourceItemUi) -> Unit,
    onDismiss: () -> Unit,
) {
    val spec = LocalSkin.current
    AnimatedVisibility(
        visible = source != null,
        enter = SourceMotion.sheetEnter(),
        exit = SourceMotion.sheetExit(),
    ) {
        if (source == null) return@AnimatedVisibility
        Box(Modifier.fillMaxSize()) {
            // 遮罩层：点击关闭抽屉；颜色取皮肤 scrim 自带 alpha。
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color(spec.palette.scrim))
                    .clickable(onClick = onDismiss),
            )
            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Color(spec.palette.paperRaised))
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                BasicText(
                    text = source.name,
                    style = TextStyle(
                        color = Color(spec.palette.textPrimary),
                        fontSize = 17.sp,
                    ),
                )
                BasicText(
                    text = "${domainOf(source.url)} · ${source.statusText(nowMs)}",
                    style = TextStyle(
                        color = Color(spec.palette.textTertiary),
                        fontSize = 12.sp,
                    ),
                )
                RuleList(ruleItems)
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BasicText(
                        text = if (source.enabled) "已启用" else "已停用",
                        style = TextStyle(color = Color(spec.palette.textSecondary), fontSize = 14.sp),
                    )
                    Row(
                        modifier = Modifier,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TestButton(onClick = { onTest(source) })
                        MinSwitch(enabled = source.enabled) { checked -> onToggle(source, checked) }
                    }
                }
            }
        }
    }
}

/** 规则项清单：逐条一行，前置墨点；空清单整体不渲染。 */
@Composable
private fun RuleList(ruleItems: List<String>) {
    if (ruleItems.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ruleItems.forEach { rule ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BasicText(
                    text = "·",
                    style = TextStyle(color = Color(LocalSkin.current.palette.gold1)),
                )
                BasicText(
                    text = rule,
                    style = TextStyle(
                        color = Color(LocalSkin.current.palette.textSecondary),
                        fontSize = 13.sp,
                    ),
                )
            }
        }
    }
}

/** 「测试」按钮：描金细边浮起纸面。 */
@Composable
private fun TestButton(onClick: () -> Unit) {
    val spec = LocalSkin.current
    Row(
        Modifier
            .background(Color(spec.palette.paperBase), CircleShape)
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clickable(onClick = onClick),
    ) {
        BasicText(
            text = "测试",
            style = TextStyle(color = Color(spec.palette.gold1), fontSize = 13.sp),
        )
    }
}

/** 抽屉内小开关：与行内开关同口径，纯展示切换态。 */
@Composable
private fun MinSwitch(enabled: Boolean, onToggle: (Boolean) -> Unit) {
    val spec = LocalSkin.current
    Row(
        Modifier
            .background(
                if (enabled) Color(spec.palette.gold2).copy(alpha = 0.55f)
                else Color(spec.palette.paperSunken),
                CircleShape,
            )
            .clickable { onToggle(!enabled) }
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        BasicText(
            text = if (enabled) "开" else "关",
            style = TextStyle(color = Color(spec.palette.textSecondary), fontSize = 12.sp),
        )
    }
}
