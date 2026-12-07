package io.legado.app.core.host.lacquerform

/**
 * 胎体形制注记的数据模型（漆器工艺口径，只做髹饰工艺估算，不接业务存储）。
 *
 * 适用条件：常规木器 / 竹胎 / 夹纻胎的平面与缓弧表面；雕镂凹槽、剔红深雕不在本模型内折算。
 * 设计取舍：所有入参保持可空判断由 Host 层负责，模型本身只承载数值与状态，不抛异常。
 */

/** 估算结果状态码：越界与非法入参一律走状态码返回，禁止向调用方抛异常。 */
enum class LacquerformStatus {
    /** 入参合法，估算完成。 */
    OK,

    /** 面积为 NaN 或无穷大：无法参与算术，单独成码以便上层提示重新测量。 */
    NAN_INPUT,

    /** 面积为 0：没有可涂刷的胎面，不能按正常胎体估算。 */
    ZERO_AREA,

    /** 面积为负：测量方向取反才会出现，属非法入参。 */
    NEGATIVE_AREA,

    /** 曲面率越界：约定落在 [0.0, 1.0]，小于 0 或大于 1 均判非法。 */
    INVALID_CURVATURE,

    /** 边角数为负：角数不可能为负，属非法入参。 */
    INVALID_CORNER_COUNT,

    /** 面积超出工艺上限（> [LacquerformOutput.AREA_UPPER_LIMIT]）：单件胎体过大，需拆件核算。 */
    OUT_OF_RANGE_AREA
}

/** 施工难度分级：由曲率与边角数共同决定，用于排产时提示工时预留。 */
enum class LacquerformDifficulty(
    val label: String,
    /** 难度次序，越小越易；同级比较按此序。 */
    val order: Int
) {
    /** 平面少角：常规直胎。 */
    EASY("简易", 0),

    /** 缓弧或多角：需要额外收边。 */
    NORMAL("中等", 1),

    /** 满弧多角：弧面与棱角叠加，工时与损耗都上调。 */
    HARD("繁难", 2)
}

/**
 * 胎体测量入参。
 *
 * @param areaCm2 胎体展开面积，单位 cm²；约定正数且不超上限。
 * @param curvature 曲面率，0.0 为纯平面，1.0 为满弧面；约定 [0.0, 1.0]。
 * @param cornerCount 外露边角数；约定非负整数。
 */
data class LacquerformInput(
    val areaCm2: Double,
    val curvature: Double,
    val cornerCount: Int
)

/**
 * 耗漆量分解：把总耗漆量拆成基础涂布、道数放大、边角补漆三段，便于回看口径。
 *
 * @param basePaintMl 基础两道的涂布量，ml。
 * @param passBoostMl 道数超出基础两道后追加的漆量，ml。
 * @param cornerLossMl 边角补漆损耗，ml。
 * @param curveBoostAreaCm2 弧面折增出来的额外面积，cm²。
 */
data class LacquerformBreakdown(
    val basePaintMl: Double,
    val passBoostMl: Double,
    val cornerLossMl: Double,
    val curveBoostAreaCm2: Double
) {
    /** 三段漆量合计：与产出耗漆量对账用。 */
    val totalPaintMl: Double
        get() = basePaintMl + passBoostMl + cornerLossMl
}

/**
 * 估算产出：需漆面积、涂刷道数、耗漆量估算与状态说明。
 *
 * @param status 状态码；非 OK 时三个数值字段回落为确定的兜底值（0 / 基础道数），不返回 null。
 * @param coatedAreaCm2 折算后需漆面积（含曲面折增），单位 cm²。
 * @param passes 涂刷道数，区间 [BASE_PASSES, MAX_PASSES]。
 * @param paintVolumeMl 耗漆量估算，单位 ml。
 * @param difficulty 施工难度分级。
 * @param breakdown 漆量分解；非法条目给零分解。
 * @param notes 工艺注记条目：每条说明一项折算依据，便于回查。
 */
data class LacquerformOutput(
    val status: LacquerformStatus,
    val coatedAreaCm2: Double,
    val passes: Int,
    val paintVolumeMl: Double,
    val difficulty: LacquerformDifficulty,
    val breakdown: LacquerformBreakdown,
    val notes: List<String>
) {
    /** 是否可进入后续排程：仅 OK 状态视为可用。 */
    val usable: Boolean
        get() = status == LacquerformStatus.OK

    companion object {
        /** 单件胎体面积上限，单位 cm²；超过则提示拆件，避免耗漆量失真。 */
        const val AREA_UPPER_LIMIT: Double = 100000.0

        /** 单件胎体面积下限：低于此值按零面积异常处理，避免微噪声参与平均。 */
        const val AREA_LOWER_LIMIT: Double = 0.01

        /** 基础道数：平面直胎的最少涂刷遍数。 */
        const val BASE_PASSES: Int = 2

        /** 道数硬上限：曲面与边角叠加后也不超过此遍数，防止道数膨胀。 */
        const val MAX_PASSES: Int = 5

        /** 难度判 HARD 的曲率阈值。 */
        const val HARD_CURVATURE: Double = 0.7

        /** 难度判 HARD 的边角阈值。 */
        const val HARD_CORNERS: Int = 6

        /** 难度不低于 NORMAL 的曲率阈值。 */
        const val NORMAL_CURVATURE: Double = 0.3

        /** 难度不低于 NORMAL 的边角阈值。 */
        const val NORMAL_CORNERS: Int = 3

        /** 空分解兜底：非法条目共用，避免逐条造对象。 */
        val EMPTY_BREAKDOWN: LacquerformBreakdown = LacquerformBreakdown(
            basePaintMl = 0.0,
            passBoostMl = 0.0,
            cornerLossMl = 0.0,
            curveBoostAreaCm2 = 0.0
        )
    }
}
