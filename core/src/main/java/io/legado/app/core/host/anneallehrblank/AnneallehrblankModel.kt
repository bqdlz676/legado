package io.legado.app.core.host.anneallehrblank

/**
 * 琉璃料器·六种兜底包。
 * 口径：空料坯、零壁厚、负料团重、参数全 NaN、极巨（超上限）、极微（低于下限）
 * 六种输入各返回确定对象；禁止 null、禁止抛异常，归一化字段落在可行区间内。
 * 本包只做入参兜底与归一化，不承接成形计算。
 */

/** 兜底输入；present=false 表示料坯未录入（空料坯）。 */
data class BlankInput(
    val present: Boolean,
    val massG: Double,
    val wallMm: Double,
    val diameterMm: Double
)

/** 单字段归一化状态：原值可用 / 换兜底默认值 / 钳到下限 / 钳到上限。 */
enum class FieldState(val label: String) {
    OK("原值可用"),
    FALLBACK("兜底默认"),
    CLAMP_MIN("钳到下限"),
    CLAMP_MAX("钳到上限")
}

/** 单字段归一化产物：数值与其状态成对返回，避免下游只看数值猜来源。 */
data class FieldNorm(val value: Double, val state: FieldState)

/**
 * 兜底结果。
 * 所有数值字段类型非空；fallbackApplied 标记是否经过兜底归一化，
 * valid 仅在六种缺陷都未命中时为 true；三个字段状态单独留痕。
 */
data class BlankResult(
    val code: Int,
    val defectName: String,
    val normalizedMassG: Double,
    val normalizedWallMm: Double,
    val normalizedDiameterMm: Double,
    val massState: FieldState,
    val wallState: FieldState,
    val diamState: FieldState,
    val fallbackApplied: Boolean,
    val message: String,
    val valid: Boolean
)

/** 六种缺陷 + 正常；code 固定，跨层对账按 code 取数。 */
enum class BlankDefect(val code: Int, val label: String) {
    OK(0, "正常"),
    EMPTY_PARISON(1, "空料坯"),
    ZERO_WALL(2, "零壁厚"),
    NEGATIVE_MASS(3, "负料团重"),
    ALL_NAN(4, "参数全 NaN"),
    HUGE(5, "极巨超限"),
    TINY(6, "极微不足")
}

/** 各类缺陷的处置指引；只作台账提示，不替工序下返工结论。 */
object DefectGuide {
    /**
     * 按缺陷取处置指引；指引与枚举同源，台账提示不另写一份文案表。
     * 为什么只提示不下结论：返工判定属工序决策，兜底层只给方向建议。
     */
    fun of(defect: BlankDefect): String = when (defect) {
        BlankDefect.OK -> "直接进入成形工序"
        BlankDefect.EMPTY_PARISON -> "回到录入环节补料坯信息"
        BlankDefect.ZERO_WALL -> "复核壁厚测量，避免吹制穿底"
        BlankDefect.NEGATIVE_MASS -> "复核称量记录，排除录入负号"
        BlankDefect.ALL_NAN -> "检查上游数据源是否缺字段"
        BlankDefect.HUGE -> "拆分料坯或复核量程单位"
        BlankDefect.TINY -> "补足料量或复核量程单位"
    }
}

/** 区间与兜底常量集中收口；接线侧不要在外部复刻一份口径。 */
object BlankBounds {
    const val MASS_MIN: Double = 0.01
    const val MASS_MAX: Double = 100000.0
    const val WALL_MIN: Double = 0.1
    const val WALL_MAX: Double = 20.0
    const val DIAM_MIN: Double = 1.0
    const val DIAM_MAX: Double = 1000.0
    /** NaN / Inf 兜底默认值；取排料常用中位口径，避免落零再触发除零。 */
    const val FALLBACK_MASS: Double = 100.0
    const val FALLBACK_WALL: Double = 1.0
    const val FALLBACK_DIAM: Double = 50.0
}
