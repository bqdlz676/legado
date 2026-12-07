package io.legado.app.core.host.drumrackblank

/**
 * 空态与越界场景字典。
 * 六类兜底场景：空架长、零枚数、负架高、全 NaN、极巨、极微；另列正常态作对照。
 * 为什么枚举化：Stats 按场景码计数，文案与码值固定映射，回源时不靠猜字符串。
 */
enum class DrumrackBlankScenario(val code: Int, val label: String) {
    NORMAL(0, "正常"),
    EMPTY_LENGTH(1, "空架长"),
    ZERO_COUNT(2, "零枚数"),
    NEGATIVE_HEIGHT(3, "负架高"),
    ALL_NAN(4, "全 NaN"),
    EXTREME_HUGE(5, "极巨"),
    EXTREME_MICRO(6, "极微");

    companion object {
        fun byCode(code: Int): DrumrackBlankScenario = values().firstOrNull { it.code == code } ?: NORMAL
    }
}

/**
 * 兜底结果模型：原始入参原样保留，另给一套钳制后的安全值。
 * 为什么保留原值：注记层需要说明"从什么坏值兜到什么安全值"，只存安全值会丢线索。
 * 字段全部非空非可空；isFallback 标明是否走了兜底路径。
 */
data class DrumrackBlankModel(
    val scenarioCode: Int,
    val scenarioLabel: String,
    val rawLengthMm: Double,
    val rawHeightMm: Double,
    val rawCount: Int,
    val safeLengthMm: Double,
    val safeHeightMm: Double,
    val safeCount: Int,
    val note: String,
    val isFallback: Boolean
) {
    companion object {
        // 安全默认值：架长 2000 mm、架高 400 mm、枚数 8，取注记层常用中位规格。
        const val DEFAULT_LENGTH_MM = 2000.0
        const val DEFAULT_HEIGHT_MM = 400.0
        const val DEFAULT_COUNT = 8

        // 极巨上限与极微下限：超过上限钳到上限，低于下限抬到下限。
        const val MAX_DIMENSION_MM = 1.0e7
        const val MAX_COUNT = 4096
        const val MIN_DIMENSION_MM = 1.0

        /** 正常态快照：安全值即原值，isFallback 为 false。 */
        fun normal(lengthMm: Double, heightMm: Double, count: Int): DrumrackBlankModel =
            DrumrackBlankModel(
                scenarioCode = DrumrackBlankScenario.NORMAL.code,
                scenarioLabel = DrumrackBlankScenario.NORMAL.label,
                rawLengthMm = lengthMm,
                rawHeightMm = heightMm,
                rawCount = count,
                safeLengthMm = lengthMm,
                safeHeightMm = heightMm,
                safeCount = count,
                note = "入参在有效区间内",
                isFallback = false
            )
    }
}

/**
 * 兜底钳制纯函数。
 * 所有钳制结果都是确定值：极巨压到上限，极微抬到下限，坏值回默认规格。
 */
object DrumrackBlankMath {

    /** 尺寸钳制：非有限数回默认；超过上限压上限；正而小于下限抬下限。 */
    fun clampDimension(value: Double, default: Double): Double {
        if (!value.isFinite()) {
            return default
        }
        if (value > DrumrackBlankModel.MAX_DIMENSION_MM) {
            return DrumrackBlankModel.MAX_DIMENSION_MM
        }
        if (value > 0.0 && value < DrumrackBlankModel.MIN_DIMENSION_MM) {
            return DrumrackBlankModel.MIN_DIMENSION_MM
        }
        return value
    }

    /** 枚数钳制：非正回默认；超上限压上限。 */
    fun clampCount(count: Int): Int {
        if (count <= 0) {
            return DrumrackBlankModel.DEFAULT_COUNT
        }
        if (count > DrumrackBlankModel.MAX_COUNT) {
            return DrumrackBlankModel.MAX_COUNT
        }
        return count
    }

    /** 尺寸是否落在有效量程：正有限且不超上限，供 Host 复核安全值。 */
    fun inValidRange(dimension: Double): Boolean =
        dimension.isFinite() && dimension > 0.0 && dimension <= DrumrackBlankModel.MAX_DIMENSION_MM

    /** 枚数是否落在有效量程：正整数且不超上限。 */
    fun countInValidRange(count: Int): Boolean =
        count in 1..DrumrackBlankModel.MAX_COUNT
}

/** 场景严重度注记：兜底场景按需要干预的程度排序，数值越大越优先处理。 */
object DrumrackBlankSeverity {
    private val order = mapOf(
        DrumrackBlankScenario.NORMAL.code to 0,
        DrumrackBlankScenario.EXTREME_MICRO.code to 1,
        DrumrackBlankScenario.EMPTY_LENGTH.code to 2,
        DrumrackBlankScenario.ZERO_COUNT.code to 2,
        DrumrackBlankScenario.NEGATIVE_HEIGHT.code to 3,
        DrumrackBlankScenario.EXTREME_HUGE.code to 4,
        DrumrackBlankScenario.ALL_NAN.code to 5
    )

    /** 取场景严重度序号；未登记场景记 0。 */
    fun of(scenario: DrumrackBlankScenario): Int = order[scenario.code] ?: 0
}
