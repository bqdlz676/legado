package io.legado.app.core.pagefold.shade

/**
 * 折面明暗采样：梯度参数位与该处亮度系数。
 *
 * @property u 沿折面方向的参数位，∈[0,1]，0 为折痕侧、1为翻开侧
 * @property light 亮度系数，1.0 为原色，越小越暗
 *
 * 〔为什么用纯数据类〕采样只是一帧明暗快照，不挂光源状态；同输入两次构造必相等，
 * 便于梯度回执回查与单测对照。
 *
 * 〔纯度承诺〕无 IO、无 clock、无随机；不 import android.*、androidx.*、java.io.*、java.time.*。
 */
data class ShadeSample(val u: Double, val light: Double) {

    /** 非有限值判定：脏采样不进明暗梯度，由梯度与钳制层拦回。 */
    fun isFinite(): Boolean = u.isFinite() && light.isFinite()

    companion object {
        /** 参数位下限：折痕侧。 */
        const val U_MIN: Double = 0.0

        /** 参数位上限：翻开侧。 */
        const val U_MAX: Double = 1.0
    }
}
