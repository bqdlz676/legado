package io.legado.app.core.host.rawlatex

/**
 * 髹涂分阶的数据模型：按干膜厚度把器件归入五个髹涂阶段之一。
 *
 * 口径：漆器工艺注记，厚度单位 μm（微米），数值为常规大漆工艺的经验区间。
 * 边界归属写死：区间左闭右开，恰等于边界值时归入高阶。理由见 [RawlatexStage]。
 */

/** 分阶判定状态码；非法入参走状态码，不抛异常。 */
enum class RawlatexStatus {
    /** 厚度合法，落阶完成。 */
    OK,

    /** 厚度为 NaN 或无穷大。 */
    NAN_INPUT,

    /** 厚度为负：干膜厚度不可能为负，属测量反向。 */
    NEGATIVE,

    /** 厚度超过工艺上限：超出常规漆层累积范围，需人工复核。 */
    OVERSIZED
}

/**
 * 髹涂五阶。
 *
 * 区间约定：每阶 [lowUm, highUm)，左闭右开；边界值（20 / 60 / 120 / 180）归高阶。
 * 为什么归高阶：实测厚度达到上一阶下限即满足该阶成膜厚度要求，归高阶可避免把已达标件
 * 错留在低阶返工；若归低阶，边界件会被重复打磨，违背工序递进。
 *
 * @param label 阶位中文名。
 * @param lowUm 阶位下限（含），单位 μm。
 * @param highUm 阶位上限（不含），单位 μm；[GOLD] 用正无穷表示开口区间。
 * @param recommendedPasses 该阶建议涂刷遍数。
 * @param surfaceHint 阶位表面处置提示，供排产注记取用。
 */
enum class RawlatexStage(
    val label: String,
    val lowUm: Double,
    val highUm: Double,
    val recommendedPasses: Int,
    val surfaceHint: String
) {
    /** 打底：漆灰封底，厚度最薄。 */
    BASE("打底", 0.0, 20.0, 2, "漆灰封底，找平木胎"),

    /** 中涂：逐层加厚找平。 */
    MID("中涂", 20.0, 60.0, 3, "逐层加厚，填补砂眼"),

    /** 面漆：色漆覆盖。 */
    TOP("面漆", 60.0, 120.0, 3, "色漆罩面，匀色遮底"),

    /** 推光：磨推出光的表层。 */
    POLISH("推光", 120.0, 180.0, 2, "磨推出光，收敛镜面"),

    /** 描金：最表层的装饰阶，开口区间。 */
    GOLD("描金", 180.0, Double.POSITIVE_INFINITY, 1, "描金罩明，保护纹饰"),

    /** 非法入参对应的未知阶位：不参与区间统计。 */
    UNKNOWN("未定", Double.NaN, Double.NaN, 0, "待复核");

    /** 是否为有效工艺阶位（排除 [UNKNOWN]）。 */
    val isRealStage: Boolean
        get() = this != UNKNOWN

    companion object {
        /** 工序先后次序：打底 → 中涂 → 面漆 → 推光 → 描金。 */
        val ORDER: List<RawlatexStage> = listOf(BASE, MID, TOP, POLISH, GOLD)

        /** 四个阶位边界值，单位 μm；贴边判定与测试都以此为准。 */
        val BOUNDARIES: List<Double> = listOf(MID.lowUm, TOP.lowUm, POLISH.lowUm, GOLD.lowUm)
    }
}

/**
 * 阶位元信息：工序次序、区间中值、首尾标记，供排产清单按序排列。
 *
 * @param stage 阶位。
 * @param orderIndex 工序序号，0 起。
 * @param midUm 区间中值厚度，μm；开口区间取下限加一段代表厚度。
 * @param isFirst 是否为首阶打底。
 * @param isLast 是否为末阶描金。
 */
data class RawlatexStageMeta(
    val stage: RawlatexStage,
    val orderIndex: Int,
    val midUm: Double,
    val isFirst: Boolean,
    val isLast: Boolean
)

/** 厚度测量入参。 */
data class RawlatexInput(val thicknessUm: Double)

/**
 * 落阶产出。
 *
 * @param status 判定状态。
 * @param stage 归入阶位；非法时为 [RawlatexStage.UNKNOWN]。
 * @param thicknessUm 回存实测厚度，单位 μm；供批量统计做贴边判定，非法入参回落 0.0。
 * @param bandText 区间文字注记，如 "[20, 60) μm"。
 * @param recommendedPasses 该阶建议遍数。
 * @param notes 判定说明条目。
 */
data class RawlatexOutput(
    val status: RawlatexStatus,
    val stage: RawlatexStage,
    val thicknessUm: Double,
    val bandText: String,
    val recommendedPasses: Int,
    val notes: List<String>
) {
    /** 是否为有效落阶：状态 OK 且阶位真实。 */
    val usable: Boolean
        get() = status == RawlatexStatus.OK && stage.isRealStage

    companion object {
        /** 厚度上限，单位 μm；超过即判 [RawlatexStatus.OVERSIZED]。 */
        const val THICKNESS_UPPER_LIMIT: Double = 10000.0

        /** 贴边容差，单位 μm；容差内提示复测。 */
        const val NEAR_BOUNDARY_TOLERANCE: Double = 1.0
    }
}
