package io.legado.app.ui2.fx.particle

/**
 * 粒子计数的可合并单态（monoid）：emitted 爆发发放数 / recycled 寿命回收数 / overflow 满槽牺牲数。
 *
 * 代数性质：
 *  - 单位元：[Zero] 满足 `Zero merge x == x`、`x merge Zero == x`；
 *  - 结合律：`(a merge b) merge c == a merge (b merge c)`，
 *    因此多帧 / 多端统计可以任意分组聚合，再合并到一处，结果不变。
 *
 * 纯值对象：[bump] / [merge] 都返回新实例，不改原值；累计状态留在调用层维护。
 */
class ParticleStats private constructor(
    val emitted: Int,
    val recycled: Int,
    val overflow: Int,
) {

    /** 从全零起一份新计数。 */
    constructor() : this(0, 0, 0)

    /** 计数类别，对应三个累计槽位。 */
    enum class Stat { EMITTED, RECYCLED, OVERFLOW }

    /** 对应类别 +1，返回新实例。 */
    fun bump(stat: Stat): ParticleStats = when (stat) {
        Stat.EMITTED -> copy(emitted = emitted + 1)
        Stat.RECYCLED -> copy(recycled = recycled + 1)
        Stat.OVERFLOW -> copy(overflow = overflow + 1)
    }

    /** 当前三项计数快照。 */
    fun snapshot(): Triple<Int, Int, Int> = Triple(emitted, recycled, overflow)

    /** 逐槽位相加后返回新实例；满足结合律与单位元。 */
    fun merge(other: ParticleStats): ParticleStats = ParticleStats(
        emitted = emitted + other.emitted,
        recycled = recycled + other.recycled,
        overflow = overflow + other.overflow,
    )

    private fun copy(emitted: Int = this.emitted, recycled: Int = this.recycled, overflow: Int = this.overflow) =
        ParticleStats(emitted, recycled, overflow)

    companion object {
        /** 单位元：全零计数。 */
        val Zero = ParticleStats()
    }
}
