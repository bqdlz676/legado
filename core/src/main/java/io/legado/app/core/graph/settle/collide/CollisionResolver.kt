package io.legado.app.core.graph.settle.collide

import kotlin.math.hypot

/**
 * 分离结果（不可变回执）。
 * @param placed 推开后的节点位置快照（下标与入参一一对应）。
 * @param pushes 本轮全部推开记录，按执行顺序排列。
 * @param stuck 多轮后仍未分离的残留对；只登记，不再补推。
 */
data class CollisionResult(
    val placed: List<CollisionBody>,
    val pushes: List<PushRecord>,
    val stuck: List<StuckRecord>,
)

/**
 * 碰撞分离主件（纯数值迭代，零平台依赖）。
 *
 * 为什么多轮：单轮推开只消解当前对的重叠，移动后可能与第三体重叠；
 * 有限轮次内反复消解，轮次上限防止最坏情况死循环；推不开的对交 [StuckTrace] 留痕。
 */
object CollisionResolver {

    /** 默认最大推开轮次：超过即停，残差转入 stuck 留痕。 */
    internal const val DEFAULT_MAX_PASSES = 3

    /**
     * 对节点列表执行碰撞分离。
     *
     * 边界口径：
     * - 空列表 → 空结果；
     * - [maxPasses] <= 0 回落默认轮次；[epsilon] < 0 回落 1e-3f；
     * - 每轮按 [IndexOrderPush.plan] 出计划，高序下标身体按记录位移；
     * - 一轮无任何推开即提前收敛，不空转剩余轮次；
     * - 终态仍重叠 > epsilon 的对登记为 [StuckRecord]，不补推、不加抖动；
     * - 入参列表不被修改，结果走只读回执。
     */
    fun resolve(
        bodies: List<CollisionBody>,
        epsilon: Float = 1e-3f,
        maxPasses: Int = DEFAULT_MAX_PASSES,
    ): CollisionResult {
        if (bodies.isEmpty()) return CollisionResult(emptyList(), emptyList(), emptyList())
        val safeEpsilon = if (epsilon < 0f) 1e-3f else epsilon
        val safePasses = if (maxPasses <= 0) DEFAULT_MAX_PASSES else maxPasses

        val current = bodies.map { it.copy() }.toMutableList()
        val allPushes = mutableListOf<PushRecord>()

        for (pass in 1..safePasses) {
            val records = IndexOrderPush.plan(current, safeEpsilon)
            if (records.isEmpty()) break
            allPushes += records
            val positionByIndex = current.withIndex().associate { it.value.index to it.index }
            for (record in records) {
                val bPos = positionByIndex[record.higherIndex] ?: continue
                val b = current[bPos]
                current[bPos] = b.copy(x = b.x + record.pushX, y = b.y + record.pushY)
            }
        }

        val stuck = mutableListOf<StuckRecord>()
        for (i in current.indices) {
            val a = current[i]
            for (j in i + 1 until current.size) {
                val b = current[j]
                val d = hypot(b.x - a.x, b.y - a.y)
                val residual = a.effectiveRadius() + b.effectiveRadius() - d
                if (StuckTrace.isStuck(residual, safeEpsilon)) {
                    stuck += StuckTrace.record(a.index, b.index, residual, safePasses)
                }
            }
        }
        return CollisionResult(current.toList(), allPushes, stuck)
    }
}
