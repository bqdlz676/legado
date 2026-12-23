package io.legado.app.core.graph.settle.collide

/**
 * 推不开的残留记录（不可变）。
 * @param aIndex 锚定侧下标。
 * @param bIndex 被推侧下标。
 * @param residualOverlap 多轮推开后仍残留的重叠量；> epsilon 才算卡住。
 * @param passCount 已执行的推开轮次；供上层判断是否需要扩容/降密度。
 */
data class StuckRecord(
    val aIndex: Int,
    val bIndex: Int,
    val residualOverlap: Float,
    val passCount: Int,
)

/**
 * 卡住判定与留痕（纯函数内核）。
 *
 * 为什么留痕不抖动：推不开的对在本轮只登记一次，不再反复补推；
 * 抖动来自每帧对同一残差反复加力，留痕后由上层决策（扩容/降密度/调半径），迭代层不自行补抖。
 */
object StuckTrace {

    /**
     * 残差是否仍超阈值：残留重叠大于 [epsilon] 判为卡住。
     * 边界：残差为负（已分离）或 NaN → 不卡住。
     */
    fun isStuck(residualOverlap: Float, epsilon: Float): Boolean {
        if (residualOverlap.isNaN()) return false
        return residualOverlap > epsilon
    }

    /**
     * 登记一条卡住记录；passCount <= 0 回落 1，保证轮次字段可回源。
     */
    fun record(aIndex: Int, bIndex: Int, residualOverlap: Float, passCount: Int): StuckRecord {
        val safePass = if (passCount <= 0) 1 else passCount
        return StuckRecord(aIndex, bIndex, residualOverlap, safePass)
    }
}
