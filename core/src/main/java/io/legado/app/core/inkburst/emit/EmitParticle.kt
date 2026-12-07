package io.legado.app.core.inkburst.emit

/**
 * 单粒爆发初始快照：出生点、初速向量、发射角与活力值。
 *
 * @property id 批内序号：稳定排序与回收留痕用，不跨批复用
 * @property x 出生点水平坐标（px）
 * @property y 出生点垂直坐标（px，向下为正）
 * @property vx 水平初速（px/秒）
 * @property vy 垂直初速（px/秒）
 * @property angle 发射角（弧度）
 * @property speed 初速率（px/秒）
 * @property energy 活力 [0.5, 1.0]：同批内初速分化，1.0 为最壮一粒
 */
data class EmitParticle(
    val id: Int,
    val x: Double,
    val y: Double,
    val vx: Double,
    val vy: Double,
    val angle: Double,
    val speed: Double,
    val energy: Double,
)
