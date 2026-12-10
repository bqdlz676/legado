package io.legado.app.core.motiontiming.spring

/**
 * 弹簧是否稳定：位置与目标之差在 epsilon 内，且速度足够小。
 * 双门槛防止“位置接近但仍在晃动”被误判完成。
 */
object SpringSettle {

    /** 末位浮点噪声余量：远小于可见阈值，仅吸收单精度比较边界抖动。 */
    private const val FLOAT_NOISE = 1e-6f

    /**
     * 判定是否落定。
     * @param epsilon 位置与速度共用的误差阈值，默认 0.01f
     */
    fun isSettled(
        current: Float,
        velocity: Float,
        target: Float,
        epsilon: Float = 0.01f,
    ): Boolean {
        // 位置门槛：误差必须落在 epsilon 内（余量吸收单精度末位抖动）
        val posOk = abs(current - target) <= epsilon + FLOAT_NOISE
        // 速度门槛：速度大说明即将越过，位置再近也不能算稳定
        val velOk = abs(velocity) <= epsilon + FLOAT_NOISE
        return posOk && velOk
    }

    /** 局部绝对值，避免引入多余数学依赖。 */
    private fun abs(v: Float): Float = if (v < 0f) -v else v
}
