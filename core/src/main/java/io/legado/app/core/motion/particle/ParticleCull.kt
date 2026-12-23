package io.legado.app.core.motion.particle

/**
 * 带权淘汰候选项：粒子标识与淘汰权重。
 *
 * @property id 粒子序号（同批内唯一；并列淘汰时按它稳定排序）
 * @property weight 留存权重：越大越优先保留；非有限值收敛为 0（最易被淘汰）
 */
data class Weighted(
    val id: Int,
    val weight: Double,
)

/**
 * 超预算淘汰：按权重淘汰低权粒子，并列时按 id 升序稳定决出，禁抖动。
 *
 * 〔为什么需要本件〕掉帧降槽时必须确定性地砍粒子：同一批候选、同一保留数，两次淘汰的
 * 存活集合与淘汰顺序完全一致，避免每帧粒子来回横跳（视觉抖动）。权重高者留；权重并列时
 * 先入列（id 小）者留。
 *
 * 〔分工边界〕本件只排序与截断；不持粒子池、不回收槽位。既有对照：
 * `core/host/inkparticle` 持超预算丢弃的状态快照；本件是无状态纯函数。
 *
 * 〔纯度承诺〕无 IO、无 clock、无随机；排序结果仅由候选项内容决定。
 */
object ParticleCull {

    /**
     * 保留下来的候选项：权重降序、id 升序，截断前 [keep] 个。
     *
     * @param keep 保留数；≤0 返回空表
     */
    fun keep(items: List<Weighted>, keep: Int): List<Weighted> {
        if (keep <= 0) return emptyList()
        return ordered(items).take(keep)
    }

    /**
     * 被淘汰项的 id 序列：按淘汰先后排列（先淘汰权重最低者），供留痕与回放。
     */
    fun eliminatedIds(items: List<Weighted>, keep: Int): List<Int> {
        val safeKeep = keep.coerceAtLeast(0)
        return ordered(items).drop(safeKeep).map { it.id }
    }

    /** 稳定排序：权重降序优先；非有限权重按 0 计；并列按 id 升序。 */
    private fun ordered(items: List<Weighted>): List<Weighted> {
        val comparator = compareByDescending<Weighted> { it.weight.takeIf { w -> w.isFinite() } ?: 0.0 }
            .thenBy { it.id }
        return items.sortedWith(comparator)
    }
}
