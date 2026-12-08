package io.legado.app.core.host.hingeleafblank

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * 绕开木作—六种兜底 Host。
 * 职责：把六类异常输入分别归类，并回填/钳制成确定的有限数值；
 * 任何分支不返回 null、不抛异常。归一化只在分类完成后进行，类别始终反映原始入参。
 */
object HingeLeafBlankHost {

    /** 回填默认箱长：兜底箱体的标准口径，保证空态也有可量的形制。 */
    const val DEFAULT_LENGTH = 10.0
    /** 回填默认箱宽。 */
    const val DEFAULT_WIDTH = 10.0
    /** 回填默认箱高。 */
    const val DEFAULT_HEIGHT = 10.0
    /** 回填默认板厚。 */
    const val DEFAULT_THICKNESS = 1.0
    /** 边长下限：低于此值判极微。 */
    const val MIN_DIM = 1.0
    /** 边长上限：高于此值判极巨。 */
    const val MAX_DIM = 10000.0
    /** 板厚下限。 */
    const val MIN_THICKNESS = 0.1
    /** 板厚上限。 */
    const val MAX_THICKNESS = 50.0

    /** 主入口：分类优先，归一化在后；返回对象字段全部有限。
     * 类别始终反映原始入参，先归类再回填，保证报表能看出脏数据原本落在哪一类异常口径。 */
    fun guard(input: HingeLeafBlankInput): HingeLeafBlankResult {
        val allNonFinite = !input.length.isFinite() && !input.width.isFinite() &&
            !input.height.isFinite() && !input.thickness.isFinite()
        if (allNonFinite) {
            return build(
                HingeLeafBlankCategory.ALL_NAN,
                HingeLeafBlankResult.ERR_ALL_NAN,
                "四项参数全为 NaN 或无穷，回填默认形制",
                DEFAULT_LENGTH, DEFAULT_WIDTH, DEFAULT_HEIGHT, DEFAULT_THICKNESS, clamped = true
            )
        }

        if (input.length.isFinite() && input.length < 0.0) {
            val dims = recoverDims(input.length, input.width, input.height)
            return build(
                HingeLeafBlankCategory.NEGATIVE_LENGTH,
                HingeLeafBlankResult.ERR_NEGATIVE_LENGTH,
                "箱长为负，取绝对值后落回合法区间",
                dims.first, dims.second, dims.third,
                recoverThickness(input.thickness), clamped = true
            )
        }

        val allZero = input.length == 0.0 && input.width == 0.0 &&
            input.height == 0.0 && input.thickness == 0.0
        if (allZero) {
            return build(
                HingeLeafBlankCategory.EMPTY,
                HingeLeafBlankResult.ERR_EMPTY,
                "空箱体：四值全零，回填默认形制",
                DEFAULT_LENGTH, DEFAULT_WIDTH, DEFAULT_HEIGHT, DEFAULT_THICKNESS, clamped = true
            )
        }

        if (input.thickness == 0.0) {
            val dims = recoverDims(input.length, input.width, input.height)
            return build(
                HingeLeafBlankCategory.ZERO_THICKNESS,
                HingeLeafBlankResult.ERR_ZERO_THICKNESS,
                "板厚为零，回填默认板厚",
                dims.first, dims.second, dims.third, DEFAULT_THICKNESS, clamped = true
            )
        }

        val safeLength = sanitizeDim(input.length, DEFAULT_LENGTH)
        val safeWidth = sanitizeDim(input.width, DEFAULT_WIDTH)
        val safeHeight = sanitizeDim(input.height, DEFAULT_HEIGHT)
        val safeThickness = sanitizeThickness(input.thickness)

        // 原始值是否经过回填或取绝对值：非有限、负值都算恢复过，VALID 分支也要如实标记。
        val recovered = !input.length.isFinite() || !input.width.isFinite() ||
            !input.height.isFinite() || !input.thickness.isFinite() ||
            input.length < 0.0 || input.width < 0.0 || input.height < 0.0 || input.thickness < 0.0

        val oversize = safeLength > MAX_DIM || safeWidth > MAX_DIM || safeHeight > MAX_DIM ||
            safeThickness > MAX_THICKNESS
        if (oversize) {
            return build(
                HingeLeafBlankCategory.OVERSIZE,
                HingeLeafBlankResult.ERR_OVERSIZE,
                "参数极巨，钳制到上限以内",
                clampDim(safeLength), clampDim(safeWidth), clampDim(safeHeight),
                clampThickness(safeThickness), clamped = true
            )
        }

        val undersize = safeLength < MIN_DIM || safeWidth < MIN_DIM || safeHeight < MIN_DIM ||
            safeThickness < MIN_THICKNESS
        if (undersize) {
            return build(
                HingeLeafBlankCategory.UNDERSIZE,
                HingeLeafBlankResult.ERR_UNDERSIZE,
                "参数极微，钳制到下限以上",
                clampDim(safeLength), clampDim(safeWidth), clampDim(safeHeight),
                clampThickness(safeThickness), clamped = true
            )
        }

        return build(
            HingeLeafBlankCategory.VALID,
            HingeLeafBlankResult.OK,
            "参数合法，直通使用",
            safeLength, safeWidth, safeHeight, safeThickness, clamped = recovered
        )
    }

    /** 边长归一化：非有限回填默认，负值取绝对值，再交钳制函数落区间。 */
    private fun sanitizeDim(value: Double, fallback: Double): Double =
        if (!value.isFinite()) fallback else abs(value)

    /** 板厚归一化：非有限回填默认板厚，负值取绝对值。 */
    private fun sanitizeThickness(value: Double): Double =
        if (!value.isFinite()) DEFAULT_THICKNESS else abs(value)

    /** 边长钳制到 [MIN_DIM, MAX_DIM]。 */
    private fun clampDim(value: Double): Double =
        min(max(value, MIN_DIM), MAX_DIM)

    /** 板厚钳制到 [MIN_THICKNESS, MAX_THICKNESS]。 */
    private fun clampThickness(value: Double): Double =
        min(max(value, MIN_THICKNESS), MAX_THICKNESS)

    /** 三边回填工具：逐边归一化后返回三元组。 */
    private fun recoverDims(length: Double, width: Double, height: Double): Triple<Double, Double, Double> =
        Triple(
            clampDim(sanitizeDim(length, DEFAULT_LENGTH)),
            clampDim(sanitizeDim(width, DEFAULT_WIDTH)),
            clampDim(sanitizeDim(height, DEFAULT_HEIGHT))
        )

    /** 板厚回填工具：归一化后钳制。 */
    private fun recoverThickness(thickness: Double): Double =
        clampThickness(sanitizeThickness(thickness))

    /** 默认形制输入：空态回填的标准箱体，供初始化与测试基准复用。 */
    fun defaultInput(): HingeLeafBlankInput =
        HingeLeafBlankInput(DEFAULT_LENGTH, DEFAULT_WIDTH, DEFAULT_HEIGHT, DEFAULT_THICKNESS)

    /** 归一化后的三边：按长、宽、高顺序返回，供分布统计逐边取用。 */
    fun normalizedSides(result: HingeLeafBlankResult): List<Double> =
        listOf(result.normalizedLength, result.normalizedWidth, result.normalizedHeight)

    /** 结果描述：一句话带类别与归一化形制，供日志与清单直出。 */
    fun describe(result: HingeLeafBlankResult): String =
        "${result.category.name}：${result.message}（板厚 ${result.normalizedThickness}）"

    /** 结果组装：统一错误码与类别对应，消息固定可追溯。 */
    private fun build(
        category: HingeLeafBlankCategory,
        errorCode: Int,
        message: String,
        length: Double,
        width: Double,
        height: Double,
        thickness: Double,
        clamped: Boolean
    ): HingeLeafBlankResult = HingeLeafBlankResult(
        ok = category == HingeLeafBlankCategory.VALID,
        category = category,
        errorCode = errorCode,
        message = message,
        normalizedLength = length,
        normalizedWidth = width,
        normalizedHeight = height,
        normalizedThickness = thickness,
        clamped = clamped
    )
}
