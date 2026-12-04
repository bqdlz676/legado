package io.legado.app.core.text.layout.inkburst

/**
 * 回收：清出界与到寿 / 非法粒子；活粒子超容量时按 age 降序淘汰最老的一批。
 *
 * 口径：
 *  - 出界判定为闭框外：x / y 任一落在框 [minX,maxX]×[minY,maxY] 之外即回收；
 *  - [maxAlive] ≤ 0 判 `clamped`，回落 [DEFAULT_MAX_ALIVE] 512；
 *  - 超容量淘汰标 `culled`：age 最大者先淘汰（陈墨让位新墨），淘汰数如实上报，不静默丢弃。
 */
object Recycle {

    /** 回收框（闭区间）；坐标单位与粒子同坐标系。 */
    data class Bounds(
        val minX: Double,
        val minY: Double,
        val maxX: Double,
        val maxY: Double,
    )

    /** maxAlive ≤0 回落默认容量；512 对齐高端机同屏粒子档，低端由上层再降 count。 */
    const val DEFAULT_MAX_ALIVE: Int = 512

    /**
     * 回收一帧粒子。
     *
     * @param particles 入口粒子。
     * @param bounds 存活框；框外即回收。
     * @param maxAlive 存活容量上限；≤0 回落默认 512 并标 `clamped`。
     */
    fun recycle(
        particles: List<InkParticle>,
        bounds: Bounds,
        maxAlive: Int,
    ): RecycleResult {
        val clamped = maxAlive <= 0
        val capacity = if (clamped) DEFAULT_MAX_ALIVE else maxAlive

        val kept = ArrayList<InkParticle>()
        var recycled = 0
        for (p in particles) {
            val inBounds = p.x >= bounds.minX && p.x <= bounds.maxX &&
                p.y >= bounds.minY && p.y <= bounds.maxY
            if (!p.invalid && p.isAlive && inBounds) {
                kept.add(p)
            } else {
                recycled += 1
            }
        }

        var culled = 0
        val finalAlive = if (kept.size > capacity) {
            // age 降序：最老的在前先淘汰；同龄按 id 取稳定次序，避免同批随机抖动。
            val survivors = kept
                .sortedWith(compareByDescending<InkParticle> { it.ageMs }.thenBy { it.id })
                .drop(kept.size - capacity)
            culled = kept.size - capacity
            survivors
        } else {
            kept
        }
        return RecycleResult(
            alive = finalAlive,
            recycledCount = recycled,
            culledCount = culled,
            clamped = clamped,
        )
    }
}

/**
 * 回收回执：留存活粒子 + 本帧回收数 + 超容量淘汰数 + 容量参数是否被钳制。
 *
 * @param alive 留存的存活粒子。
 * @param recycledCount 本帧因出界 / 到寿 / 非法被回收的粒数（不含 culled）。
 * @param culledCount 超容量按 age 淘汰的粒数。
 * @param clamped 容量上限 ≤0 被回落到默认值时为真。
 */
data class RecycleResult(
    val alive: List<InkParticle>,
    val recycledCount: Int,
    val culledCount: Int,
    val clamped: Boolean,
)
