package io.legado.app.core.inkburst.step

/**
 * 墨爆粒子步进态：位置、速度、剩余寿命与已活时长。
 *
 * 〔为什么需要本件〕积分器与回收器只搬运这份不可变快照，每步产出新拷贝；
 * 不在原对象上改字段，保证一帧内旧态仍可回放对照。
 *
 * @property lifeMs 剩余寿命（ms）；≤0 即到期，待回收
 * @property ageMs 已活时长（ms）；由步长累加，不读系统钟
 */
data class BurstParticle(
    val id: Int,
    val x: Double,
    val y: Double,
    val vx: Double,
    val vy: Double,
    val lifeMs: Long,
    val ageMs: Long,
) {
    /** 是否到期：剩余寿命耗尽即回收；ageMs 不参与判活。 */
    val isExpired: Boolean get() = lifeMs <= 0L
}
