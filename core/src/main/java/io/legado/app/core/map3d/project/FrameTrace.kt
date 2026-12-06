package io.legado.app.core.map3d.project

import io.legado.app.core.map3d.terrain.LodTier

/**
 * 一帧渲染留痕（不可变快照，纯 JVM 值对象）。
 *
 * @param tier 本帧归档 LOD 档位
 * @param visibleCells 实际可见格数
 * @param culledCount 本帧剔除数（近平面 / 背面 / 出界等，按调用方口径累加）
 * @param downgraded 本帧是否发生过预算降档
 */
data class FrameTrace(
    val tier: LodTier,
    val visibleCells: Int,
    val culledCount: Int,
    val downgraded: Boolean,
) {

    /** 本帧涉及总格数 = 可见 + 剔除；计数不为负。 */
    val totalCells: Int get() = visibleCells.coerceAtLeast(0) + culledCount.coerceAtLeast(0)

    companion object {

        /** 空帧基线：指定档位，可见 / 剔除归零，未降档。 */
        fun empty(tier: LodTier): FrameTrace = FrameTrace(tier, visibleCells = 0, culledCount = 0, downgraded = false)
    }
}
