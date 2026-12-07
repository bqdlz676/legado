package io.legado.app.core.pagefold.crease

/**
 * 折痕采样点（页坐标系，y 向下，单位与页面尺寸一致）。
 *
 * @property x 横向坐标
 * @property y 纵向坐标
 * @property t 折痕参数位，∈[0,1]，0 为折痕起点、1 为终点
 *
 * 〔为什么用不可变数据类〕采样点只是几何值，不挂渲染状态；同输入两次构造必相等，
 * 便于采样回执回查与单测对照。
 *
 * 〔纯度承诺〕无 IO、无 clock、无随机；不 import android.*、androidx.*、java.io.*、java.time.*。
 */
data class CreasePoint(val x: Double, val y: Double, val t: Double) {

    /** 非有限值判定：脏点（NaN / ±Inf）不进折痕链，由采样与边界层拦回。 */
    fun isFinite(): Boolean = x.isFinite() && y.isFinite() && t.isFinite()

    companion object {
        /** 参数位下限：折痕起点。 */
        const val T_MIN: Double = 0.0

        /** 参数位上限：折痕终点。 */
        const val T_MAX: Double = 1.0
    }
}
