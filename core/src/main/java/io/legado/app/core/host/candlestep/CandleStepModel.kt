package io.legado.app.core.host.candlestep

/**
 * 烛焰高度阶模型：把高度原值、落阶序号、阶名、区间上下界与错误码收口在不可变快照里。
 * 为什么区间上下界也进模型：落阶判定的等值归属必须可回源，测试与 Stats 都能直接核对边界写死值。
 * 适用条件：高度单位统一为毫米；非法输入也落本对象，靠 errorCode 区分，绝不返回 null。
 */
data class CandleStepModel(
    val height: Double,
    val levelIndex: Int,
    val levelName: String,
    val lowerBound: Double,
    val upperBound: Double,
    val errorCode: Int,
    val errorMessage: String
) {

    /** 成功判读：errorCode 为 0 才算合法；非法快照 levelIndex 固定为 -1。 */
    val isValid: Boolean
        get() = errorCode == 0

    /** 是否落在区间内闭下界、开下界的写死口径，供测试回源核对。 */
    val withinBounds: Boolean
        get() = isValid && height >= lowerBound && height < upperBound

    /** 是否穗阶：最低档，火苗刚起，供文案层按阶位取图标。 */
    val isSpur: Boolean
        get() = isValid && levelIndex == 0

    /** 是否芯阶：第二档，火苗成形。 */
    val isCore: Boolean
        get() = isValid && levelIndex == 1

    /** 是否苗阶：第三档，火苗拔高。 */
    val isSeedling: Boolean
        get() = isValid && levelIndex == 2

    /** 是否焰阶：第四档，火势旺盛。 */
    val isFlame: Boolean
        get() = isValid && levelIndex == 3

    /** 是否炬阶：最高档，火势最旺。 */
    val isTorch: Boolean
        get() = isValid && levelIndex == 4

    /** 阶位序号是否在写死五档内：非法快照为 -1，恒不通过。 */
    val levelIndexValid: Boolean
        get() = levelIndex in CandleStepModel.LEVEL_NAMES.indices

    companion object {
        /** 高度含 NaN/Inf，无法比较边界。 */
        const val ERR_NAN = 1

        /** 高度为负，烛焰高度物理上不可能为负。 */
        const val ERR_NEGATIVE = 2

        /** 高度超量程，避免极值落进炬阶污染统计。 */
        const val ERR_OUT_OF_RANGE = 3

        /** 高度量程上限：毫米计，超过判非法，不做静默截断。 */
        const val MAX_HEIGHT = 1.0e6

        /** 五阶名顺序写死，与上下界表一一对应；禁止运行时改名，等值归属靠这个顺序判定。 */
        val LEVEL_NAMES: List<String> = listOf("穗", "芯", "苗", "焰", "炬")

        /** 各阶上界（开区间）：穗[−∞,1.0)、芯[1.0,2.5)、苗[2.5,4.0)、焰[4.0,6.0)、炬[6.0,+∞)。 */
        val UPPER_BOUNDS: List<Double> = listOf(1.0, 2.5, 4.0, 6.0, Double.POSITIVE_INFINITY)

        /** 各阶下界（闭区间），与上界表对齐；等值归上阶，故下界含本阶。 */
        val LOWER_BOUNDS: List<Double> = listOf(
            Double.NEGATIVE_INFINITY, 1.0, 2.5, 4.0, 6.0
        )

        /** 阶位数：写死五阶，供遍历与测试核对，禁止运行时增删档位。 */
        const val LEVEL_COUNT = 5

        /** 按下标取上界；越界返回 NaN，保证外部索引探测不抛异常。 */
        fun upperBoundAt(index: Int): Double = UPPER_BOUNDS.getOrElse(index) { Double.NaN }

        /** 按下标取下界；越界返回 NaN，口径同上界访问器。 */
        fun lowerBoundAt(index: Int): Double = LOWER_BOUNDS.getOrElse(index) { Double.NaN }

        /** 按序号造合法阶位快照的内部对照件：不做边界校验，仅供同包聚合与测试对账。 */
        fun at(index: Int, height: Double): CandleStepModel = CandleStepModel(
            height = height,
            levelIndex = index,
            levelName = LEVEL_NAMES.getOrElse(index) { "" },
            lowerBound = LOWER_BOUNDS.getOrElse(index) { Double.NaN },
            upperBound = UPPER_BOUNDS.getOrElse(index) { Double.NaN },
            errorCode = 0,
            errorMessage = ""
        )

        /** 非法快照工厂：阶名留空、区间填 NaN，调用方必须先看 isValid 再取阶位。 */
        fun invalid(height: Double, code: Int, message: String): CandleStepModel =
            CandleStepModel(
                height = height,
                levelIndex = -1,
                levelName = "",
                lowerBound = Double.NaN,
                upperBound = Double.NaN,
                errorCode = code,
                errorMessage = message
            )
    }
}
