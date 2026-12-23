package io.legado.app.ui2.fx.particle

/**
 * 单粒墨爆粒子：纯数值快照，不含渲染、不含随机源，可在纯 JVM 单测中复算。
 *
 * @property x 当前横坐标（px，相对爆发点坐标系）。
 * @property y 当前纵坐标（px，向下为正）。
 * @property vx 水平速度（px/秒），与 dt 积分保证帧率无关。
 * @property vy 垂直速度（px/秒）。
 * @property life 剩余寿命（秒）；≤0 即视为熄灭，由发射器回收。
 * @property maxLife 总寿命（秒），用于进度归一化。
 * @property size 墨点直径（px）。
 * @property seed 整型种子；方向、速度、寿命形态全部由它派生，禁止使用 Random。
 */
data class Particle(
    val x: Float,
    val y: Float,
    val vx: Float,
    val vy: Float,
    val life: Float,
    val maxLife: Float,
    val size: Float,
    val seed: Int,
) {

    /** 寿命未耗尽即在册；回收由发射器把 life 置 0 后释放槽位。 */
    val alive: Boolean
        get() = life > 0f

    /** 生命周期进度：0f 刚爆发 → 1f 熄灭；maxLife 非法时收敛到 1f。 */
    fun progress(): Float {
        if (maxLife <= 0f) return 1f
        return (1f - life / maxLife).coerceIn(0f, 1f)
    }
}
