package io.legado.app.core.host.birdcageform

import kotlin.math.PI
import kotlin.math.ceil

/**
 * 形制测算宿主。
 * 所有越界情况都返回带错误码的确定对象，不抛异常；
 * 除零在条距校验处先行拦截，几何函数内部不再做防御性重复判断。
 */
class BirdcageformHost {

    /**
     * 主入口：三件套入参 → 形制结果。
     * 校验顺序先脏值（NaN / 负 / 零）后区间，脏值优先暴露，避免区间判断在 NaN 上误判。
     */
    fun evaluate(diameter: Double, height: Double, spacing: Double): BirdcageformResult {
        val code = validate(diameter, height, spacing)
        if (code != FORMAT_OK) {
            return invalidResult(code, messageOf(code))
        }
        val circumference = circumferenceOf(diameter)
        val count = barCountOf(circumference, spacing)
        val volume = cavityVolumeOf(diameter, height)
        return BirdcageformResult(
            valid = true,
            errorCode = FORMAT_OK,
            message = messageOf(FORMAT_OK),
            barCount = count,
            barLength = height,
            cavityVolume = volume,
            circumference = circumference
        )
    }

    /** 重载：从模型入参对象进入，行为与数值入口一致；复用同一校验路径，避免两套口径漂移。 */
    fun evaluate(input: BirdcageformInput): BirdcageformResult =
        evaluate(input.diameter, input.height, input.spacing)

    /**
     * 逐项校验，返回首个不通过的错误码；全部通过返回 [FORMAT_OK]。
     * 为什么先查 NaN：NaN 与任何数比较都为 false，若先比区间会漏判成区间错。
     */
    fun validate(diameter: Double, height: Double, spacing: Double): Int {
        if (diameter.isNaN() || height.isNaN() || spacing.isNaN()) {
            return FORMAT_ERR_NAN
        }
        if (diameter < 0.0) {
            return FORMAT_ERR_DIAMETER
        }
        if (diameter == 0.0) {
            return FORMAT_ERR_DIAMETER_ZERO
        }
        if (height < 0.0) {
            return FORMAT_ERR_HEIGHT
        }
        if (spacing == 0.0) {
            return FORMAT_ERR_SPACING_ZERO
        }
        if (spacing < 0.0) {
            return FORMAT_ERR_SPACING_NEG
        }
        if (diameter < DIAMETER_MIN || diameter > DIAMETER_MAX) {
            return FORMAT_ERR_DIAMETER_RANGE
        }
        if (height < HEIGHT_MIN || height > HEIGHT_MAX) {
            return FORMAT_ERR_HEIGHT_RANGE
        }
        if (spacing < SPACING_MIN || spacing > SPACING_MAX) {
            return FORMAT_ERR_SPACING_RANGE
        }
        return FORMAT_OK
    }

    /** 圈周长：圆径乘圆周率，是均分条数的基准。 */
    internal fun circumferenceOf(diameter: Double): Double = PI * diameter

    /**
     * 需条数：周长 / 条距后向上取整。
     * 为什么向上取整：若向下取整，实际条距会比设定值偏大，笼面变疏；
     * 取整后条数偏多、条距偏小，工艺上宁可密一点也不漏缝。
     */
    internal fun barCountOf(circumference: Double, spacing: Double): Int {
        val raw = circumference / spacing
        val rounded = ceil(raw).toInt()
        return if (rounded < 1) 1 else rounded
    }

    /** 笼腔体积：直圆柱内膛，半径为口径之半，高为上下圈净高。 */
    internal fun cavityVolumeOf(diameter: Double, height: Double): Double {
        val radius = diameter / 2.0
        return PI * radius * radius * height
    }

    /** 错误码到可读注记的映射；新增错误码必须在此补一条，否则返回兜底文案。 */
    fun messageOf(code: Int): String = when (code) {
        FORMAT_OK -> "形制成立，可进入穿条工序"
        FORMAT_ERR_NAN -> "入参含 NaN，无法进入几何计算"
        FORMAT_ERR_DIAMETER -> "笼径为负，口径方向不成立"
        FORMAT_ERR_DIAMETER_ZERO -> "笼径为零，内膛收口成线"
        FORMAT_ERR_HEIGHT -> "笼高为负，净高不成立"
        FORMAT_ERR_SPACING_ZERO -> "条距为零，存在除零风险，已拦下"
        FORMAT_ERR_SPACING_NEG -> "条距为负，中距方向不成立"
        FORMAT_ERR_DIAMETER_RANGE -> "笼径超出可加工区间"
        FORMAT_ERR_HEIGHT_RANGE -> "笼高超出可绑扎区间"
        FORMAT_ERR_SPACING_RANGE -> "条距超出可行区间"
        else -> "未知错误码"
    }

    /** 把结果压成一行工艺注记，供台账落盘或界面展示。 */
    fun describe(result: BirdcageformResult): String = when {
        result.valid -> "笼径形制：条数 ${result.barCount}，单条长 ${result.barLength} mm，腔体积 ${"%.1f".format(result.cavityVolume)} mm³"
        else -> "形制不成立：${result.message}"
    }

    /** 笼面侧面积：圈周长乘净高，估料与糊面时用。 */
    internal fun surfaceAreaOf(diameter: Double, height: Double): Double =
        circumferenceOf(diameter) * height

    /** 实际条距：周长除以实条数；条数为零时记零，不除零。 */
    internal fun actualSpacingOf(circumference: Double, barCount: Int): Double =
        if (barCount == 0) 0.0 else circumference / barCount

    /** 备料条长：净高加上下装圈余量；余量只加一次，两头分摊在同一根条上。 */
    fun plannedBarLength(height: Double, margin: Double = MARGIN_DEFAULT): Double =
        height + margin

    /** 立方毫米折立方厘米：按 1000 进位，容量读账用。 */
    fun toCubicCentimeter(volumeMm3: Double): Double = volumeMm3 / MM3_PER_CM3

    /**
     * 由基础结果派生细目；非法结果派生项全部记零。
     * 为什么单独一层：几何基础结果保持精简，派生量按需取用，互不污染。
     */
    fun buildDetail(result: BirdcageformResult): BirdcageformDetail {
        if (!result.valid) {
            return BirdcageformDetail(result, 0.0, 0.0, 0.0, 0.0)
        }
        val surface = result.circumference * result.barLength
        val pitch = actualSpacingOf(result.circumference, result.barCount)
        val planned = plannedBarLength(result.barLength)
        val cm3 = toCubicCentimeter(result.cavityVolume)
        return BirdcageformDetail(result, surface, pitch, planned, cm3)
    }

    /** 批量测算：逐件走同一校验，非法件保留错误码对象，不中断整批。 */
    fun batchEvaluate(inputs: List<BirdcageformInput>): List<BirdcageformResult> =
        inputs.map { evaluate(it) }

    /** 两件腔体积比较：前者大返回 1，小返回 -1，持平 0；非法件按零体积计，排序口径确定可复现。 */
    fun compareVolume(a: BirdcageformResult, b: BirdcageformResult): Int =
        a.cavityVolume.compareTo(b.cavityVolume)

    /** 取默认可行区间对象；区间口径与包内常量同源，外部不另配一套边界。 */
    fun bounds(): BirdcageformBounds = defaultBounds()

    /** 是否落在可行区间：复用校验逻辑，不另立一套判断口径。 */
    fun isWithinBounds(diameter: Double, height: Double, spacing: Double): Boolean =
        validate(diameter, height, spacing) == FORMAT_OK

    /** 上下圈数量：常规笼作固定两道圈；圈数不随入参浮动，排料按固定二圈备料。 */
    fun ringCount(): Int = RING_COUNT

    /**
     * 两件腔体积比：前者 / 后者；后者体积非正时记 0，避免除零。
     * 用于同批笼品看大小档次差距。
     */
    fun volumeRatio(numerator: BirdcageformResult, denominator: BirdcageformResult): Double =
        if (denominator.cavityVolume <= 0.0) 0.0
        else numerator.cavityVolume / denominator.cavityVolume

    /** 派生细目压成一行注记，含实际条距与备料条长。 */
    fun describeDetail(detail: BirdcageformDetail): String = when {
        detail.base.valid -> "实际条距 ${"%.2f".format(detail.actualSpacing)} mm，备料条长 ${"%.1f".format(detail.plannedBarLength)} mm，体积 ${"%.1f".format(detail.volumeCubicCm3)} cm³"
        else -> "细目不成立：${detail.base.message}"
    }
}
