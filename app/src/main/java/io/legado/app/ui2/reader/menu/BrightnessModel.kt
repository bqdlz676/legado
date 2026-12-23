package io.legado.app.ui2.reader.menu

/**
 * 屏幕亮度纯数值模型：档位夹在 [MIN]..[MAX]，增量叠加后再夹取。
 *
 * 为何不直接取系统亮度值：阅读页亮度走应用内叠层（dim 层 alpha），0.1 为保底可读下限，
 * 1.0 为不加叠层；负数 / 超 1 都在本层夹掉，渲染层不必再判边界。
 */
object BrightnessModel {

    /** 亮度下限：低于此值正文不可读，不允许再暗。 */
    const val MIN = 0.1f

    /** 亮度上限：满屏不叠暗层。 */
    const val MAX = 1.0f

    /** 把亮度值夹回 [MIN]..[MAX]；NaN 不参与比较，按下限兜底，避免 alpha 变 NaN 崩渲染。 */
    fun clamp(v: Float): Float {
        if (v.isNaN()) return MIN
        return v.coerceIn(MIN, MAX)
    }

    /** 当前亮度 [cur] 叠加增量 [delta] 后夹取；正负增量均支持，结果不出区间。 */
    fun apply(delta: Float, cur: Float): Float = clamp(cur + delta)
}
