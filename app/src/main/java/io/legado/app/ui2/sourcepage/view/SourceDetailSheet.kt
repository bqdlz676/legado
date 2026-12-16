package io.legado.app.ui2.sourcepage.view

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import io.legado.app.ui.components.InkHalfSheet
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui2.skin.compose.LocalSkin
import io.legado.app.ui2.sourcepage.SourcePageTokens
import io.legado.app.ui2.sourcepage.state.SourceItemUi

/**
 * 书源详情半屏 Sheet：规则项清单 + 最近检查时间 + 启用开关 +「测试」按钮。
 *
 * 容器复用既有合规半屏壳 [InkHalfSheet]（切片-11 §5.1 逐字落地）：纸白底 #F7F1E6、金色 1px 边框、
 * 顶部 4dp 金色横杠 + 两端金点、最大高度屏 ×60%、跟手下拉关闭、遮罩下沉 8dp 暗化 40%，
 * 全部由壳单源收口；本件只填内容槽，不再自写遮罩 / 抽屉面板 / 拖拽指示条。
 *
 * - [source] 为 null 时 Sheet 关闭，退场弹簧由壳内 [InkHalfSheet] 接管；
 * - [ruleItems] 为该源已解析出的规则名清单，可能为空（尚未解析），空清单不画占位行；
 * - 启用开关切换回调 [onToggle]；「测试」按钮回调 [onTest]，由上层发起联网探活；
 * - 遮罩点击 / 跟手下拉 / 返回键关闭统一回 [onDismiss]。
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
    InkHalfSheet(
        visible = source != null,
        onDismiss = onDismiss,
        title = source?.name ?: "",
        content = {
            val current = source ?: return@InkHalfSheet
            SourceDetailBody(
                source = current,
                ruleItems = ruleItems,
                nowMs = nowMs,
                onToggle = onToggle,
                onTest = onTest,
            )
        },
    )
}

/** Sheet 内容槽：域名 · 检查时间 → 规则清单 → 启用态与操作按钮。 */
@Composable
private fun SourceDetailBody(
    source: SourceItemUi,
    ruleItems: List<String>,
    nowMs: Long,
    onToggle: (SourceItemUi, Boolean) -> Unit,
    onTest: (SourceItemUi) -> Unit,
) {
    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceLg),
    ) {
        BasicText(
            text = "${domainOf(source.url)} · ${source.statusText(nowMs)}",
            style = TextStyle(
                color = Color(LocalSkin.current.palette.textTertiary),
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
                style = TextStyle(color = Color(LocalSkin.current.palette.textSecondary), fontSize = 14.sp),
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TestButton(onClick = { onTest(source) })
                MinSwitch(enabled = source.enabled) { checked -> onToggle(source, checked) }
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
                if (enabled) Color(spec.palette.gold2).copy(alpha = SourcePageTokens.DISABLED_GOLD_ALPHA)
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
