package io.legado.app.ui.map.view.astro

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.legado.app.ui.map.host.CosmosDirection
import io.legado.app.ui.map.host.CosmosLinkState
import io.legado.app.ui.map.host.CosmosPhase
import io.legado.app.ui.map.host.CosmosSnapshot
import io.legado.app.ui.map.port.CosmosEntry
import io.legado.app.ui.map.port.CosmosRegistryPort

/**
 * FU-240 宇宙观双向闭环视觉层（乙-3 天球与历法盘，挂载 D17；规格 §FU-240）。
 *
 * 双向规则：
 *  - 历法盘点入 → 天球定位对应星区（[CosmosDirection.FROM_DIAL]）；
 *  - 天球选星 → 回历法盘高亮当日节卦（[CosmosDirection.FROM_SKY]）。
 *
 * 状态可回溯：每次跨向跳转前压入快照；返回键弹回进入前状态。回溯栈为空时返回入口
 * 置灰，不崩溃。登记条目经 [CosmosRegistryPort.byId] 只读查询，未命中留空，不造占位条目。
 *
 * Host 侧 [CosmosLinkState] / [CosmosSnapshot] 只读引用；渲染层不持 View、不 startActivity。
 */

/** 双向闭环视觉帧：由 [CosmosLinkState] 纯算拆出落点与可用位。 */
data class CosmosLinkVisualFrame(
    val direction: CosmosDirection,
    val phase: CosmosPhase,
    val dialLabel: String,
    val focusedSector: String?,
    val highlightedGua: String?,
    val sectorTitle: String?,
    val backEnabled: Boolean,
    val backDepth: Int,
    val entryEnabled: Boolean,
    val showMessage: Boolean,
    val message: String?,
)

/** FU-240 双向闭环视觉决策纯函数件（不依赖 Compose / Android 运行时，JVM 可单测）。 */
object CosmosLinkVisualPlan {

    /** 由 host 快照与登记端口推导视觉帧。 */
    fun build(
        state: CosmosLinkState,
        registry: CosmosRegistryPort? = null,
    ): CosmosLinkVisualFrame {
        val entry: CosmosEntry? = state.focusedSector?.let { registry?.byId(it) }
        return CosmosLinkVisualFrame(
            direction = state.direction,
            phase = state.phase,
            dialLabel = dialLabel(state.dialYear, state.dialMonth, state.dialDay),
            focusedSector = state.focusedSector,
            highlightedGua = state.highlightedGua,
            sectorTitle = entry?.title,
            backEnabled = state.backStack.isNotEmpty(),
            backDepth = state.backStack.size,
            entryEnabled = state.deityAvailable && state.phase == CosmosPhase.READY,
            showMessage = state.phase != CosmosPhase.READY,
            message = state.message,
        )
    }

    /** 回溯目标：栈顶快照；栈空返回 null（返回键置灰）。 */
    fun restoreTarget(state: CosmosLinkState): CosmosSnapshot? = state.backStack.lastOrNull()

    /** 回溯落点校验：两快照逐字段相等即回到进入前状态。 */
    fun snapshotMatches(a: CosmosSnapshot, b: CosmosSnapshot): Boolean = a == b

    /** 历法盘定位标签；未定位（年 0）回落占位，不编日期。 */
    fun dialLabel(year: Int, month: Int, day: Int): String =
        if (year <= 0) "历法盘未定位" else "$year 年 $month 月 $day 日"

    /** 闭环方向中文标签。 */
    fun directionLabel(direction: CosmosDirection): String = when (direction) {
        CosmosDirection.IDLE -> "未进入闭环"
        CosmosDirection.FROM_DIAL -> "自历法盘进入天球"
        CosmosDirection.FROM_SKY -> "自天球选星回历法盘"
    }

    /** 高亮卦位标签；未高亮回落占位。 */
    fun guaLabel(highlightedGua: String?): String = highlightedGua?.takeIf { it.isNotEmpty() } ?: "卦位未高亮"

    /** 星区标签：登记条目命中取条目名，否则落所选星区 id。 */
    fun sectorLabel(focusedSector: String?, sectorTitle: String?): String =
        sectorTitle ?: focusedSector ?: "星区未聚焦"
}

/**
 * FU-240 双向闭环 Composable。
 *
 * @param state host 侧不可变快照。
 * @param registry 宇宙观登记端口（只读查询；null 时星区名回落所选 id）。
 * @param onEnterDial 自历法盘进入意图回调（视觉层只登记意图，收口归 host）。
 * @param onSelectStar 自天球选星意图回调。
 * @param onBack 返回键意图回调（弹回进入前快照）。
 * @param modifier 外层修饰符。
 */
@Composable
fun CosmosLinkView(
    state: CosmosLinkState,
    registry: CosmosRegistryPort? = null,
    onEnterDial: () -> Unit = {},
    onSelectStar: (String) -> Unit = {},
    onBack: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val frame = CosmosLinkVisualPlan.build(state, registry)
    Column(modifier = modifier.padding(12.dp)) {
        BasicText(CosmosLinkVisualPlan.directionLabel(frame.direction))
        BasicText("历法盘：" + frame.dialLabel)
        BasicText("星区：" + CosmosLinkVisualPlan.sectorLabel(frame.focusedSector, frame.sectorTitle))
        BasicText("高亮卦位：" + CosmosLinkVisualPlan.guaLabel(frame.highlightedGua))

        Row(modifier = Modifier.padding(vertical = 8.dp)) {
            BasicText(if (frame.entryEnabled) "进入闭环" else "闭环入口置灰")
            BasicText("　返回（栈深 ${frame.backDepth}）")
        }

        if (frame.showMessage) {
            frame.message?.let { BasicText(it) }
        }
    }
}
