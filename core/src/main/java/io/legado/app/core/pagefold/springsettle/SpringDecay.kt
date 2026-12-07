package io.legado.app.core.pagefold.springsettle

import kotlin.math.exp

/**
 * 衰减相位快照：相对平衡点的位移 x 与速度 v。
 *
 * @property x 位移，0 表示已回平衡点
 * @property v 速度（与位移同单位 / 秒）
 *
 * 〔为什么用纯数据类〕相位只是一帧运动快照，不挂弹簧参数；同输入两次构造必相等。
 */
data class SpringPhase(val x: Double, val v: Double) {

    /** 非有限值判定：坏相位不进判据与过冲回查。 */
    fun isFinite(): Boolean = x.isFinite() && v.isFinite()

    companion object {
        /** 平衡点静止相位：收敛目标态。 */
        val RESTED: SpringPhase = SpringPhase(0.0, 0.0)
    }
}

/**
 * 单帧衰减回执。
 *
 * @property phase 收口后的相位；非法入参为 [SpringPhase.RESTED]
 * @property criticalAligned 规格是否处于临界阻尼态；非临界时解析式只作近似参考
 * @property valid 规格、初相位与时间增量是否成立
 */
data class DecayFrame(
    val phase: SpringPhase,
    val criticalAligned: Boolean,
    val valid: Boolean,
)

/**
 * 临界阻尼衰减求值：按临界阻尼解析闭式解推一帧位移与速度。
 *
 * 〔为什么需要本件〕折面回弹按临界阻尼收口（最快直落、无晃）；闭式解比数值积分省
 * 步长敏感性，同一 dtMs 两次求值必得同一相位，便于回查。时间增量由调用方逐帧传入，
 * 本件不读系统钟。
 *
 * 〔解析式〕ω=√(k/m)，x(t)=(x0+(v0+ωx0)t)·e^{−ωt}，v(t)=e^{−ωt}(v0−ω(v0+ωx0)t)。
 *
 * 〔规则〕
 * - 规格非法、初相位非有限、或 dtMs<0：[valid]=false，相位落 [SpringPhase.RESTED]。
 * - dtMs=0：原样回初相位（零增量不产生衰减）。
 * - 规格非临界时仍按闭式给出参考帧，但 [criticalAligned]=false，交上层取舍。
 *
 * 〔纯度承诺〕纯函数；无 IO、无 clock、无随机。
 */
object SpringDecay {

    /** 毫秒换秒系数：物理式按秒推导，dtMs 入参后在此换算。 */
    private const val MS_PER_SECOND: Double = 1000.0

    /**
     * 推一帧衰减相位。
     *
     * @param spec 弹簧规格
     * @param x0 初位移
     * @param v0 初速度
     * @param dtMs 距上一帧的毫秒增量，≥0；本件不造时间，只消费入参
     */
    fun evaluate(spec: SpringSpec, x0: Double, v0: Double, dtMs: Long): DecayFrame {
        if (!spec.valid || !x0.isFinite() || !v0.isFinite() || dtMs < 0L) {
            return DecayFrame(SpringPhase.RESTED, criticalAligned = false, valid = false)
        }
        val omega = spec.naturalFreq
        val t = dtMs / MS_PER_SECOND
        val envelope = exp(-omega * t)
        val b = v0 + omega * x0
        val x = (x0 + b * t) * envelope
        val v = envelope * (v0 - omega * b * t)
        return DecayFrame(
            phase = SpringPhase(x = x, v = v),
            criticalAligned = spec.state == SpringSpec.State.CRITICAL,
            valid = true,
        )
    }
}
