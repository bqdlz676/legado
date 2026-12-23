package io.legado.app.ui2.skin.compose

/**
 * 皮肤未命中计数的可合并单态（monoid）。
 *
 * 代数性质：
 *  - 单位元：[Zero] 满足 `Zero merge x == x`；
 *  - 结合律：`(a merge b) merge c == a merge (b merge c)`，
 *    因此多端 / 多批次统计可以任意分组聚合，再合并到一处，结果不变。
 *
 * 纯值对象：[bump] / [merge] 都返回新实例，不改原值；全局计数留在调用层维护。
 */
class SkinMissStats private constructor(private val count: Int) {

    /** 从 0 起一份新计数。 */
    constructor() : this(0)

    /** 返回计数 +1 的新实例，不修改本实例。 */
    fun bump(): SkinMissStats = SkinMissStats(count + 1)

    /** 当前计数值快照。 */
    fun snapshot(): Int = count

    /** 合并两份计数：数值相加后返回新实例。 */
    fun merge(other: SkinMissStats): SkinMissStats = SkinMissStats(count + other.count)

    companion object {
        /** 单位元：零计数。 */
        val Zero = SkinMissStats()
    }
}
