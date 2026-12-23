package io.legado.app.core.pageflip.settle

/**
 * 收敛相位：位移 x（相对平衡点）与速度 v。
 *
 * @property x 位移，0 表示已回平衡点
 * @property v 速度，0 表示瞬时静止
 *
 * 〔为什么用纯数据类〕相位只是一帧运动快照，不挂弹簧参数；同输入两次构造必相等，
 * 便于轨迹回查与单测对照。
 */
data class SettlePhase(val x: Double, val v: Double) {

    /** 非有限值判定：坏相位不进收敛判据，由规则层拦回。 */
    fun isFinite(): Boolean = x.isFinite() && v.isFinite()

    companion object {
        /** 平衡点静止相位：收敛目标态。 */
        val RESTED: SettlePhase = SettlePhase(0.0, 0.0)
    }
}
