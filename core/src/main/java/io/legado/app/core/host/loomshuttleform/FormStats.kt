package io.legado.app.core.host.loomshuttleform

/**
 * 构件几何核算结果：冲程、偏摆、公差余量三项主指标，附带派生比率与适配评级。
 *
 * 指标口径：
 * - [effectiveStrokeMm] 有效冲程：构件在投梭方向上的投影长度，越小代表角度损耗越大。
 * - [longitudinalSwingMm] 纵向偏摆：构件端点在垂直冲程方向上的位移量。
 * - [lateralSwingMm] 横向偏摆：构件宽度随安装角摆开的侧向占用量。
 * - [toleranceMarginMm] 公差余量：可装空间扣掉偏摆与磨损后的剩余，负值表示超差。
 * - [projectedAreaMm2] 投影占位面积：有效冲程乘宽度，估算安装占位。
 * - [swingRatio] 偏摆占比：纵向偏摆占原长比例，衡量角度带来的侧向晃动。
 * - [marginRatio] 余量率：余量占可装空间比例，便于跨尺寸横向比较。
 * - [lossRatio] 角度损耗率：1 − cosθ，安装角吃掉的冲程比例。
 * - [shapeLabel] 形状分类文字，[grade] 适配评级，[note] 供界面直接取用。
 */
data class FormStats(
    val effectiveStrokeMm: Double,
    val longitudinalSwingMm: Double,
    val lateralSwingMm: Double,
    val toleranceMarginMm: Double,
    val angleDeg: Double,
    val projectedAreaMm2: Double,
    val swingTotalMm: Double,
    val swingRatio: Double,
    val marginRatio: Double,
    val lossRatio: Double,
    val shapeLabel: String,
    val grade: String,
    val note: String
) {

    companion object {
        /** 余量充足阈值：毫米，≥5 记 A 级。 */
        const val GRADE_A_MM: Double = 5.0

        /** 余量偏紧阈值：毫米，0–5 记 B 级，负值记 C 级。 */
        const val GRADE_B_MM: Double = 0.0

        /**
         * 非法入参兜底对象：全部数值置零、角度置零。
         *
         * 为什么需要兜底：越界入参不抛异常，调用方仍必须拿到一个非空确定对象，
         * 不能让界面层再判 null；这里给出语义明确的零值而非随机 NaN。
         */
        fun invalid(): FormStats = FormStats(
            effectiveStrokeMm = 0.0,
            longitudinalSwingMm = 0.0,
            lateralSwingMm = 0.0,
            toleranceMarginMm = 0.0,
            angleDeg = 0.0,
            projectedAreaMm2 = 0.0,
            swingTotalMm = 0.0,
            swingRatio = 0.0,
            marginRatio = 0.0,
            lossRatio = 0.0,
            shapeLabel = "",
            grade = "C",
            note = "入参非法：未参与几何核算"
        )

        /** 按余量分段给出文字判定；分段阈值写死，避免各处口径不一。 */
        fun marginLabel(marginMm: Double): String = when {
            marginMm >= GRADE_A_MM -> "余量充足"
            marginMm >= GRADE_B_MM -> "余量偏紧"
            else -> "角度超差：余量为负"
        }

        /** 适配评级：A 充足、B 偏紧、C 超差，与余量分段同口径。 */
        fun gradeOf(marginMm: Double): String = when {
            marginMm >= GRADE_A_MM -> "A"
            marginMm >= GRADE_B_MM -> "B"
            else -> "C"
        }
    }

    /** 有效冲程不得超过构件原长：投影几何的基本自检条件。 */
    fun strokeWithinLength(lengthMm: Double): Boolean =
        effectiveStrokeMm <= lengthMm + 1.0E-9

    /** 适配是否可用：余量非负即不超差，B 级偏紧但仍可装配。 */
    fun isAdequate(): Boolean = toleranceMarginMm >= GRADE_B_MM

    /** 投影面积自检：不得为负。 */
    fun areaNonNegative(): Boolean = projectedAreaMm2 >= 0.0

    /** 总偏摆自检：纵横向偏摆之和不得超过原长与宽度之和。 */
    fun swingWithinBounds(lengthMm: Double, widthMm: Double): Boolean =
        swingTotalMm <= lengthMm + widthMm + 1.0E-9

    /** 角度损耗文字：损耗率两成以内记轻微，五成以上记严重。 */
    fun lossLabel(): String = when {
        lossRatio >= 0.5 -> "损耗严重"
        lossRatio >= 0.2 -> "损耗明显"
        else -> "损耗轻微"
    }
}
