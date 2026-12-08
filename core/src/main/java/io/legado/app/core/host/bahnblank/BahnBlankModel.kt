package io.legado.app.core.host.bahnblank

/**
 * 枋件空态兜底的六种输入变体。
 *
 * 规格要求：无构件、单斗、跨度 0、尺寸全 NaN、极繁、极简六类输入，
 * 各回确定对象，不许 null、不许崩。变体枚举把六类口径固定下来，宿主按类兜底。
 */
enum class BahnVariant(
    /** 变体编号，回查用。 */
    val code: Int,
    /** 变体名分回显。 */
    val label: String
) {
    /** 无构件：列表为空，什么都不落。 */
    EMPTY(1, "无构件"),

    /** 单斗：仅一件，无副件。 */
    SINGLE(2, "单斗"),

    /** 跨度为零：贴梁短枋，跨度落零。 */
    ZERO_SPAN(3, "跨度为零"),

    /** 尺寸全缺：宽高跨度全 NaN，回默认尺寸。 */
    ALL_NAN(4, "尺寸全缺"),

    /** 极繁：数量与尺寸超上限，钳制到上限。 */
    OVERLOADED(5, "极繁"),

    /** 极简：数量与尺寸贴下限，落到极小值保底。 */
    MINIMAL(6, "极简");

    companion object {
        /** 按编号查变体；查无回 EMPTY，保证入口永远落到确定变体，不会落到 null。 */
        fun ofCode(code: Int): BahnVariant = entries.firstOrNull { it.code == code } ?: EMPTY

        /** 全部分名导出，供空态图例列举；一次取全避免前端再遍历枚举。 */
        fun labels(): List<String> = entries.map { it.label }

        /** 按名分查变体；查无回 EMPTY，与按编号同口径，入口永远落到确定变体。 */
        fun ofLabel(label: String): BahnVariant =
            entries.firstOrNull { it.label == label } ?: EMPTY
    }
}

/**
 * 兜底输入记录。
 *
 * 原始录入量原样保留，宿主兜底后的确定值落在结果对象里；
 * 两层分开，便于回查录入到底缺了什么。
 */
data class BahnBlankInput(
    /** 输入变体类别。 */
    val variant: BahnVariant,
    /** 录入件数。 */
    val count: Int,
    /** 录入跨度（尺）。 */
    val span: Double,
    /** 录入宽（尺）。 */
    val width: Double,
    /** 录入高（尺）。 */
    val height: Double
) {

    /** 是否含量 NaN：跨度、宽、高任一项非数值即视为尺寸全缺的候选；提早识别缺值，避免 NaN 混进后续比较。 */
    val hasNaN: Boolean
        get() = span.isNaN() || width.isNaN() || height.isNaN()

    /** 是否含无穷：超上限的另一路入口，统一按极繁钳制；与 NaN 两路分开判断，口径不混。 */
    val hasInfinite: Boolean
        get() = span.isInfinite() || width.isInfinite() || height.isInfinite()

    companion object {
        // 缺省跨度：尺寸全缺时回此保底值，单位尺。
        const val FALLBACK_SPAN = 1.0
        // 缺省宽：保底宽。
        const val FALLBACK_WIDTH = 3.0
        // 缺省高：保底高。
        const val FALLBACK_HEIGHT = 2.0

        // 极繁件数上限：超过即钳制，防止粒子与渲染量失控。
        const val OVERLOAD_COUNT = 999
        // 极繁跨度上限（尺）。
        const val OVERLOAD_SPAN = 100.0
        // 极繁宽上限（尺）。
        const val OVERLOAD_WIDTH = 50.0
        // 极繁高上限（尺）。
        const val OVERLOAD_HEIGHT = 50.0

        // 极简保底跨度：小于此值抬到此值，避免零尺寸除零。
        const val MINIMAL_SPAN = 0.01
        // 极简保底宽。
        const val MINIMAL_WIDTH = 0.01
        // 极简保底高。
        const val MINIMAL_HEIGHT = 0.01

        // 极简判定阈值：件数不超过此值且尺寸贴底，归极简。
        const val MINIMAL_COUNT = 1
    }
}
