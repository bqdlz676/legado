package io.legado.app.core.host.warfireblank

/**
 * 兜底输入。
 * cause 标记六种边界情形之一，Host 按情形走确定的归一化路径；数值字段保留原始越界值。
 * 六种情形：empty 空墩台、zeroFuel 零燃料、negativeHeight 负高度、
 * allNaN 参数全 NaN、huge 极巨、tiny 极微。
 */
data class BlankInput(
    val height: Double,
    val fuel: Double,
    val weather: Double,
    val cause: String
) {
    companion object {
        /** 空墩台：台高与燃料皆缺省为零。 */
        fun empty() = BlankInput(0.0, 0.0, 0.5, "empty")

        /** 零燃料：墩台在但柴草未备。 */
        fun zeroFuel() = BlankInput(10.0, 0.0, 0.6, "zeroFuel")

        /** 负高度：录入错误，高度为负。 */
        fun negativeHeight() = BlankInput(-5.0, 10.0, 0.6, "negativeHeight")

        /** 参数全 NaN：传感读数丢失。 */
        fun allNaN() = BlankInput(Double.NaN, Double.NaN, Double.NaN, "allNaN")

        /** 极巨：高度与燃料超出现实量程。 */
        fun huge() = BlankInput(1.0e9, 1.0e9, 1.0, "huge")

        /** 极微：数值逼近机器零。 */
        fun tiny() = BlankInput(1.0e-12, 1.0e-12, 0.5, "tiny")
    }
}

/**
 * 兜底结果。
 * 所有字段均为确定值：失败/兜底时数值以 0.0 或钳制值填充，note 说明处置口径，禁止 null。
 */
data class BlankResult(
    val handled: Boolean,
    val statusCode: Int,
    val heightM: Double,
    val fuelKg: Double,
    val weather: Double,
    val viewDistanceKm: Double,
    val safe: Boolean,
    val note: String
)

/** 六种边界情形的状态码集中定义，Stats 分布统计与此共用。 */
object BlankCode {
    /** 空墩台 */
    const val EMPTY = 10

    /** 零燃料 */
    const val ZERO_FUEL = 11

    /** 负高度已钳制为零 */
    const val NEG_HEIGHT = 12

    /** 全 NaN 按零值兜底 */
    const val ALL_NAN = 13

    /** 极巨已封顶 */
    const val HUGE = 14

    /** 极微按零处理 */
    const val TINY = 15
}

/** 批量兜底汇总：按状态码计数，recovery 为已处置条目占比。 */
data class BlankSummary(
    val total: Int,
    val handledCount: Int,
    val recoveryRate: Double,
    val byCode: Map<Int, Int>,
    val notes: List<String>
)

/**
 * 结果健全度检查：allFinite 表示数值字段无 NaN/无穷，
 * withinRange 表示已落在量程内，displayable 表示可直接上屏展示。
 */
data class BlankCheck(
    val allFinite: Boolean,
    val withinRange: Boolean,
    val displayable: Boolean
)

/** 六种 cause 标识集中处：Host 分派与测试对照都用这组常量，避免字符串漂移。 */
object BlankCause {
    const val EMPTY = "empty"
    const val ZERO_FUEL = "zeroFuel"
    const val NEG_HEIGHT = "negativeHeight"
    const val ALL_NAN = "allNaN"
    const val HUGE = "huge"
    const val TINY = "tiny"
}
