package io.legado.app.ui.map.view

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.legado.app.ui.map.host.GpuForegroundGate

/**
 * FU-503 GPU 前台互斥门视觉层（乙-2 地图壳，挂载 D17；规格 §FU-503）。
 *
 * 指示口径：当前持有者单独成行；被抢占降级方以「静态帧」行列出；
 * [GpuForegroundGate.release] 幂等——释放非持有者 / 空门均为 no-op，不抛异常、不回滚状态。
 * 本件只读快照渲染；释放决策经 [GpuGateVisualPlan.releaseSafe] 收口，副作用登记在 host 门。
 */

/** FU-503 互斥门视觉决策纯函数件（不依赖 Compose / Android 运行时，JVM 可单测）。 */
object GpuGateVisualPlan {

    /** 释放结果：真正交还持有权 / 幂等空释放。 */
    enum class ReleaseOutcome { RELEASED, NOOP }

    /** 门状态指示模型（不可变快照）。 */
    data class GateIndicator(
        val holder: String?,
        val held: Boolean,
        val degraded: Set<String>,
    )

    /** 由持有者与降级集合推导指示模型。 */
    fun indicator(holder: String?, degraded: Set<String>): GateIndicator =
        GateIndicator(holder = holder, held = holder != null, degraded = degraded.toSet())

    /** 持有者行文案；空闲给出占位文案。 */
    fun holderText(holder: String?): String = holder ?: "GPU 空闲"

    /** 降级静态帧视图行。 */
    data class DegradedFrameRow(val owner: String, val label: String)

    /** 降级集合 → 静态帧行；顺序按集合快照，渲染层不做二次排序。 */
    fun degradedRows(degraded: Set<String>): List<DegradedFrameRow> =
        degraded.map { owner -> DegradedFrameRow(owner, "静态帧：$owner") }

    /**
     * 释放决策：先判当前持有者再放行；幂等口径由 host 门兜底。
     *
     * @return [ReleaseOutcome.RELEASED] 当且仅当入参 owner 是当前持有者；
     *         非持有者 / 空门释放记 [ReleaseOutcome.NOOP]，不抛异常。
     */
    fun releaseSafe(gate: GpuForegroundGate, owner: String): ReleaseOutcome {
        val wasHolder = gate.currentHolder() == owner
        gate.release(owner)
        return if (wasHolder) ReleaseOutcome.RELEASED else ReleaseOutcome.NOOP
    }
}

/**
 * FU-503 互斥门状态指示 Composable。
 *
 * @param holder 当前持有者 owner；null 表示门空闲。
 * @param degraded 被抢占降级为静态帧的 owner 集合。
 */
@Composable
fun GpuGateView(
    holder: String?,
    degraded: Set<String>,
    modifier: Modifier = Modifier,
) {
    val indicator = GpuGateVisualPlan.indicator(holder, degraded)
    Column(modifier = modifier.fillMaxWidth()) {
        BasicText(
            text = "持有者：${GpuGateVisualPlan.holderText(indicator.holder)}",
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
        GpuGateVisualPlan.degradedRows(indicator.degraded).forEach { row ->
            BasicText(
                text = row.label,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            )
        }
    }
}
