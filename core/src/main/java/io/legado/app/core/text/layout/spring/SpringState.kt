package io.legado.app.core.text.layout.spring

import kotlin.math.abs

/**
 * 弹簧瞬时状态：当前位置 [value]、当前速度 [velocity]（单位/秒）、目标位置 [target]。
 *
 * 〔为什么需要本件〕积分层每帧只搬运一个不可变三元组；目标中途改变时，调用方新建状态并
 * 原样带上当前速度，速度不随目标跳变（见 [SpringStep]），本件只承载数值，不做推进。
 *
 * 〔收敛口径〕[isSettled] 要求位置误差与速度同时低于阈值：位置贴近目标但速度仍在冲，
 * 不算收敛；速度很小但位置还悬在远处，也不算收敛。两条都满足才允许上层停帧。
 *
 * 〔纯度承诺〕不可变数据类，无 IO、无 clock、无随机；不 import 平台与 ui 包。
 */
data class SpringState(
    val value: Double,
    val velocity: Double,
    val target: Double,
) {

    /** 当前位移 = value − target；正值表示在目标上方（右侧），负值在下方（左侧）。 */
    val displacement: Double get() = value - target

    /**
     * 是否已收敛到目标：|value − target| 与 |velocity| 同时低于阈值。
     *
     * @param spec 弹簧参数（预留：阈值未来可按档位从 spec 取，当前用固定默认阈值）
     */
    fun isSettled(spec: SpringSpec): Boolean {
        // spec 为预留档位挂钩：阈值未来可按弹簧档位放宽/收紧，当前固定默认阈值。
        return abs(value - target) <= POSITION_EPS && abs(velocity) <= VELOCITY_EPS
    }

    companion object {
        /** 位置收敛阈值：误差在此内视为到位（单位与 value 同量纲）。 */
        const val POSITION_EPS: Double = 1e-2

        /** 速度收敛阈值：速度绝对值在此内视为停住（单位/秒）。 */
        const val VELOCITY_EPS: Double = 1e-2
    }
}
