package io.legado.app.core.host.mortarwearblank

/**
 * 兜底快照：命中类别与纠正后三段值的扁平形态，供注记层只读引用。
 */
data class MortarWearBlankStats(
    val kindLabel: String,
    val radius: Double,
    val lever: Double,
    val weight: Double,
    val isFallback: Boolean
) {

    /** 快照自身：不可变 data class，返回 this。 */
    fun snapshot(): MortarWearBlankStats = this

    companion object {
        /** 空快照：类别留空、数值归零、非兜底占位。 */
        val Empty = MortarWearBlankStats("", 0.0, 0.0, 0.0, false)
    }
}
