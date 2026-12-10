package io.legado.app.ui.map.view.astro

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.legado.app.core.sky.SolarDialGeometry2
import io.legado.app.core.sky.SolarDialGeometryContract2
import io.legado.app.ui.map.host.SolarTermDialPhase
import io.legado.app.ui.map.host.SolarTermDialState

/**
 * FU-238 节气盘与卦条视觉层（乙-3 天球与历法盘，挂载 D17；规格 §FU-238）。
 *
 * 数据来源：只读消费甲-3 纯算门面 [SolarDialGeometry2]——
 *  `dialPoints(): List<DialPoint>`（24 节气刻度点位）、
 *  `guaSegments(): List<GuaSegment>`（12 消息卦段弧）；契约 [SolarDialGeometryContract2] 不改。
 *
 * 三态落点：纯算未就绪 → 空盘骨架（24 刻度位 + 12 卦段位），禁空白；
 * 加载 → 骨架保持；失败 → 骨架 + 原因角标。就绪帧回写实盘点位 / 卦段。
 *
 * 命名避让：既有 host 件 `SolarTermDialView` 已占名，本视觉件以 Render 后缀落位，不覆盖。
 */

/** 节气刻度位槽位；[real] = false 表示骨架占位（未接纯算结论）。 */
data class DialNodeSlot(
    val index: Int,
    val termName: String,
    val angleDeg: Double,
    val real: Boolean,
)

/** 卦段弧槽位；[real] = false 表示骨架占位。 */
data class DialArcSlot(
    val index: Int,
    val guaName: String,
    val startDeg: Double,
    val endDeg: Double,
    val real: Boolean,
)

/** 节气盘视觉帧：由 [SolarTermDialState] 纯算拆出渲染清单。 */
data class SolarTermDialRenderFrame(
    val phase: SolarTermDialPhase,
    val skeletonVisible: Boolean,
    val nodes: List<DialNodeSlot>,
    val arcs: List<DialArcSlot>,
    val showMessage: Boolean,
    val message: String?,
)

/** FU-238 节气盘视觉决策纯函数件（不依赖 Compose / Android 运行时，JVM 可单测）。 */
object SolarTermDialRenderPlan {

    /** 空盘骨架刻度位总数：二十四节气。 */
    const val SKELETON_NODE_COUNT: Int = 24

    /** 空盘骨架卦段总数：十二辟卦。 */
    const val SKELETON_ARC_COUNT: Int = 12

    /** 相邻刻度周向间隔（度）：周天 360° / 24。 */
    const val NODE_STEP_DEG: Double = 15.0

    /** 每卦段周向跨度（度）：周天 360° / 12。 */
    const val ARC_SEGMENT_DEG: Double = 30.0

    /** 由 host 快照推导视觉帧；骨架态出 24 + 12 占位槽位，禁空白。 */
    fun build(state: SolarTermDialState): SolarTermDialRenderFrame {
        val nodes: List<DialNodeSlot>
        val arcs: List<DialArcSlot>
        if (state.skeletonVisible) {
            nodes = skeletonNodes()
            arcs = skeletonArcs()
        } else {
            nodes = state.nodes.map {
                DialNodeSlot(index = it.index, termName = it.termName, angleDeg = it.angleDeg, real = true)
            }
            arcs = state.arcs.map {
                DialArcSlot(
                    index = it.index,
                    guaName = it.guaName,
                    startDeg = it.startDeg,
                    endDeg = it.endDeg,
                    real = true,
                )
            }
        }
        return SolarTermDialRenderFrame(
            phase = state.phase,
            skeletonVisible = state.skeletonVisible,
            nodes = nodes,
            arcs = arcs,
            showMessage = state.phase != SolarTermDialPhase.READY,
            message = state.message,
        )
    }

    /** 甲-3 门面直消费位：把纯算点位 / 卦段映射为实盘槽位（就绪态接线与单测核对用）。 */
    fun fromGeometry(
        points: List<SolarDialGeometryContract2.DialPoint>,
        segments: List<SolarDialGeometryContract2.GuaSegment>,
    ): Pair<List<DialNodeSlot>, List<DialArcSlot>> {
        val nodes = points.map {
            DialNodeSlot(index = it.index, termName = it.termName, angleDeg = it.angleDeg, real = true)
        }
        val arcs = segments.map {
            DialArcSlot(
                index = it.index,
                guaName = it.guaName,
                startDeg = it.startDeg,
                endDeg = it.endDeg,
                real = true,
            )
        }
        return nodes to arcs
    }

    /** 甲-3 门面直连快照：就绪态接线位；直接转发 [SolarDialGeometry2] 点位 / 卦段门面。 */
    fun geometrySnapshot(): Pair<List<DialNodeSlot>, List<DialArcSlot>> =
        fromGeometry(SolarDialGeometry2.dialPoints(), SolarDialGeometry2.guaSegments())

    /** 空盘骨架刻度位：角度按序位铺，名称留空待纯算回填，不臆造节气名。 */
    fun skeletonNodes(): List<DialNodeSlot> =
        List(SKELETON_NODE_COUNT) { index ->
            DialNodeSlot(
                index = index,
                termName = "",
                angleDeg = index * NODE_STEP_DEG,
                real = false,
            )
        }

    /** 空盘骨架卦段位：起止角按段铺，卦名留空待纯算回填。 */
    fun skeletonArcs(): List<DialArcSlot> =
        List(SKELETON_ARC_COUNT) { index ->
            val start = index * ARC_SEGMENT_DEG
            DialArcSlot(
                index = index,
                guaName = "",
                startDeg = start,
                endDeg = start + ARC_SEGMENT_DEG,
                real = false,
            )
        }

    /** 刻度位标签：骨架位落占位角标，实盘落节气名 + 角度。 */
    fun nodeLabel(node: DialNodeSlot): String =
        if (node.real) "${node.termName} ${"%.1f".format(node.angleDeg)}°"
        else "刻度 ${node.index + 1}"

    /** 卦段标签：骨架位落占位段号，实盘落卦名 + 起止角。 */
    fun arcLabel(arc: DialArcSlot): String =
        if (arc.real) "${arc.guaName} ${"%.1f".format(arc.startDeg)}°–${"%.1f".format(arc.endDeg)}°"
        else "卦段 ${arc.index + 1}"
}

/**
 * FU-238 节气盘 Composable。
 *
 * @param state host 侧不可变快照。
 * @param modifier 外层修饰符。
 */
@Composable
fun SolarTermDialRender(
    state: SolarTermDialState,
    modifier: Modifier = Modifier,
) {
    val frame = SolarTermDialRenderPlan.build(state)
    Column(modifier = modifier.padding(12.dp)) {
        frame.nodes.forEach { node ->
            BasicText(SolarTermDialRenderPlan.nodeLabel(node))
        }
        frame.arcs.forEach { arc ->
            BasicText(SolarTermDialRenderPlan.arcLabel(arc))
        }
        if (frame.showMessage) {
            frame.message?.let { BasicText(it) }
        }
    }
}
