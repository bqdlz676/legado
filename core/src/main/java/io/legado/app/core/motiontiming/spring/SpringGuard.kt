package io.legado.app.core.motiontiming.spring

/**
 * 弹簧参数兜底：三档分别夹到合法物理区间，
 * 非法配置也能得到可解、不发散的弹簧。
 */
object SpringGuard {

    /** 刚度下限：过低弹簧几乎不回弹。 */
    private const val MIN_STIFFNESS = 1f

    /** 刚度上限：过高等效硬切换，失去弹性观感。 */
    private const val MAX_STIFFNESS = 2000f

    /** 阻尼下限：过弱会长期震荡不止。 */
    private const val MIN_DAMPING = 1f

    /** 阻尼上限：过强直接变成阻尼滑块，无回弹。 */
    private const val MAX_DAMPING = 120f

    /** 质量下限：越界质量会让固有频率失真。 */
    private const val MIN_MASS = 0.1f

    /** 质量上限：越界质量同上，统一收进常用区间。 */
    private const val MAX_MASS = 10f

    /** 规整弹簧参数，返回夹到合法区间后的新 spec。 */
    fun sanitize(spec: SpringSpec): SpringSpec {
        val k = spec.stiffness.coerceIn(MIN_STIFFNESS, MAX_STIFFNESS)
        val c = spec.damping.coerceIn(MIN_DAMPING, MAX_DAMPING)
        val m = spec.mass.coerceIn(MIN_MASS, MAX_MASS)
        return SpringSpec(k, c, m)
    }
}
