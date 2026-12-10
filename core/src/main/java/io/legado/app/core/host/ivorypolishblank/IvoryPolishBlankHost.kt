package io.legado.app.core.host.ivorypolishblank

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * 六种兜底 Host。
 * 纯函数：同一入参重复兜底结果一致；任何异常输入都落到确定的 IvoryBlankResult，不抛异常。
 */
class IvoryPolishBlankHost {

    companion object {
        /** 合法尺寸上限（毫米）：与形制包口径一致，超此值按极巨夹紧。 */
        const val MAX_DIM: Double = IvoryBlankLimits.MAX_DIM
        /** 合法尺寸下限（毫米）：低于此值按极微夹紧到下限。 */
        const val MIN_DIM: Double = IvoryBlankLimits.MIN_DIM
        /** 空坯料 / 全 NaN 回补默认坯：长 60、宽 40、壁厚 5。 */
        const val DEFAULT_LENGTH: Double = IvoryBlankLimits.DEFAULT_LENGTH
        const val DEFAULT_WIDTH: Double = IvoryBlankLimits.DEFAULT_WIDTH
        const val DEFAULT_WALL: Double = IvoryBlankLimits.DEFAULT_WALL
    }

    /**
     * 兜底主算路。
     * 判定优先级写死：全 NaN → 混合 NaN → 空坯料 → 零壁厚 → 负值 → 极巨 → 极微 → 正常。
     * 为什么顺序固定：一个入参可能同时踩多条边界（如负且超巨），固定顺序保证错误码可复现、可回源。
     */
    fun resolve(length: Double, width: Double, wall: Double): IvoryBlankResult {
        val lNan = length.isNaN()
        val wNan = width.isNaN()
        val tNan = wall.isNaN()

        if (lNan && wNan && tNan) {
            return build(IvoryBlankCode.ALL_NAN, length, width, wall,
                DEFAULT_LENGTH, DEFAULT_WIDTH, DEFAULT_WALL,
                "三项参数全为 NaN，回补默认坯料尺寸")
        }
        if (lNan || wNan || tNan) {
            val outL = if (lNan) DEFAULT_LENGTH else clamp(length)
            val outW = if (wNan) DEFAULT_WIDTH else clamp(width)
            val outT = if (tNan) DEFAULT_WALL else clamp(wall)
            return build(IvoryBlankCode.MIXED_NAN, length, width, wall,
                outL, outW, outT, "部分参数为 NaN，缺项回补默认值后夹紧")
        }
        if (length == 0.0 && width == 0.0 && wall == 0.0) {
            return build(IvoryBlankCode.EMPTY_BLANK, length, width, wall,
                DEFAULT_LENGTH, DEFAULT_WIDTH, DEFAULT_WALL,
                "空坯料三项皆零，回补默认坯料尺寸")
        }
        if (wall == 0.0) {
            return build(IvoryBlankCode.ZERO_WALL, length, width, wall,
                clamp(length), clamp(width), MIN_DIM,
                "壁厚为零，按最小壁厚 $MIN_DIM 回补，长宽夹紧")
        }
        if (length < 0.0 || width < 0.0 || wall < 0.0) {
            return build(IvoryBlankCode.NEGATIVE_LENGTH, length, width, wall,
                clamp(abs(length)), clamp(abs(width)), clamp(abs(wall)),
                "存在负尺寸，取绝对值后夹紧到合法区间")
        }
        if (length > MAX_DIM || width > MAX_DIM || wall > MAX_DIM) {
            return build(IvoryBlankCode.OVERSIZE, length, width, wall,
                clamp(length), clamp(width), clamp(wall),
                "尺寸超上限，夹紧到 $MAX_DIM 毫米")
        }
        if (length < MIN_DIM || width < MIN_DIM || wall < MIN_DIM) {
            return build(IvoryBlankCode.UNDERSIZE, length, width, wall,
                clamp(length), clamp(width), clamp(wall),
                "尺寸低于下限，夹紧到 $MIN_DIM 毫米")
        }
        return build(IvoryBlankCode.OK, length, width, wall, length, width, wall,
            "参数在合法区间，原样采用")
    }

    /** 批量兜底：保持输入次序，逐条落确定结果，不筛除不丢件。 */
    fun resolveBatch(items: List<Triple<Double, Double, Double>>): List<IvoryBlankResult> {
        return items.map { resolve(it.first, it.second, it.third) }
    }

    /** 批量情形码清单：与输入等长，便于按码分组对账。 */
    fun batchCodes(items: List<Triple<Double, Double, Double>>): List<IvoryBlankCode> {
        return resolveBatch(items).map { it.status }
    }

    /**
     * 单维度夹紧到 [MIN_DIM, MAX_DIM]。
     * NaN 不进本函数：调用方先按默认值回补；这里只处理有限越界值。
     */
    fun clampDimension(value: Double): Double {
        return clamp(value)
    }

    /**
     * 单维度定性：返回越界情形，正常回 OK。
     * 供 Stats 按维度统计问题分布；NaN 单独标 MIXED_NAN，不与越界混淆。
     */
    fun classifyDimension(value: Double): IvoryBlankCode {
        if (value.isNaN()) {
            return IvoryBlankCode.MIXED_NAN
        }
        if (value < 0.0) {
            return IvoryBlankCode.NEGATIVE_LENGTH
        }
        if (value > MAX_DIM) {
            return IvoryBlankCode.OVERSIZE
        }
        if (value < MIN_DIM) {
            return IvoryBlankCode.UNDERSIZE
        }
        return IvoryBlankCode.OK
    }

    /** 夹紧内部实现：公开件走 [clampDimension]，保持同一口径。 */
    private fun clamp(value: Double): Double {
        return max(MIN_DIM, min(MAX_DIM, value))
    }

    /** 结果翻成一句可读说明：界面与日志直接展示，含回补后三件尺寸。 */
    fun describe(result: IvoryBlankResult): String {
        return "${result.status.label}｜回补 ${result.outLength}×${result.outWidth}×${result.outWall}"
    }

    /** 结果统一构造：兜底件 recovered=true，正常件 false；note 留判因。 */
    private fun build(
        code: IvoryBlankCode,
        inL: Double,
        inW: Double,
        inT: Double,
        outL: Double,
        outW: Double,
        outT: Double,
        note: String
    ): IvoryBlankResult {
        return IvoryBlankResult(
            status = code,
            inLength = inL,
            inWidth = inW,
            inWall = inT,
            outLength = outL,
            outWidth = outW,
            outWall = outT,
            recovered = code != IvoryBlankCode.OK,
            note = note
        )
    }

    /** 供测试与统计回查：兜底输出是否全部落在合法区间内。 */
    fun isOutOfBounds(value: Double): Boolean {
        return !value.isFinite() || value < MIN_DIM || value > MAX_DIM
    }

    /**
     * 默认坯三件尺寸回链：空态与全 NaN 兜底共用同一组默认值。
     * 为什么用 Triple 而不是新建对象：默认坯只作临时占位，下游拿到后会立刻按实测覆盖。
     */
    fun defaultBlank(): Triple<Double, Double, Double> {
        return Triple(DEFAULT_LENGTH, DEFAULT_WIDTH, DEFAULT_WALL)
    }

    /** 兜底件输出是否三件齐全合法：供 Stats 二次自检，任一维度越界即记不一致。 */
    fun resultIsConsistent(result: IvoryBlankResult): Boolean {
        return !isOutOfBounds(result.outLength) &&
            !isOutOfBounds(result.outWidth) &&
            !isOutOfBounds(result.outWall)
    }
}
