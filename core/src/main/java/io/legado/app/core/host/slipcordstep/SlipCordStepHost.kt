package io.legado.app.core.host.slipcordstep

import kotlin.math.floor

/**
 * 编次阶判定宿主。
 *
 * 入口分两层：count 为已确认的整数枚数；raw 为外部原始实数，
 * 先挡 NaN、负、零、非整数，再交整数层归阶。全程不抛异常。
 */
class SlipCordStepHost {

    /** 整数枚数归阶：按写死的闭区间判定，等值归属随枚举固化。 */
    fun classify(count: Long): StepResult {
        when {
            count < 0L -> return fail(count, StepCode.NEGATIVE, "简数为负")
            count == 0L -> return fail(count, StepCode.ZERO, "简数为零")
        }
        val tier = StepTier.fromCount(count)
        return if (tier == null) {
            fail(count, StepCode.NON_INTEGER, "未落入任何等次")
        } else {
            StepResult(
                tier = tier,
                slipCount = count,
                lowerBound = tier.minSlips,
                upperBound = tier.maxSlips,
                errorCode = StepCode.OK,
                message = "归入${tier.label}"
            )
        }
    }

    /** 批量归阶：逐枚判定，越界结果单列，不中断整批。 */
    fun classifyBatch(counts: List<Long>): List<StepResult> {
        return counts.map { classify(it) }
    }

    /**
     * 原始实数归阶：NaN/Inf 先挡；负数、零依次挡；非整数枚拒绝。
     *
     * 为什么拒绝非整数：简以枚计，半枚不成编，宁可报错也不四舍五入凑阶。
     */
    fun classifyRaw(raw: Double): StepResult {
        if (raw.isNaN() || raw.isInfinite()) {
            return fail(0L, StepCode.NOT_A_NUMBER, "输入含 NaN 或无穷大")
        }
        if (raw < 0.0) return fail(raw.toLong(), StepCode.NEGATIVE, "简数为负")
        if (raw == 0.0) return fail(0L, StepCode.ZERO, "简数为零")
        if (floor(raw) != raw) return fail(raw.toLong(), StepCode.NON_INTEGER, "简数须为整枚")
        return classify(raw.toLong())
    }

    /** 批量实数归阶：与整数批次同构，便于上层统一汇总。 */
    fun classifyRawBatch(raws: List<Double>): List<StepResult> {
        return raws.map { classifyRaw(it) }
    }

    /** 阶边界表：五阶依次陈列，供上层展示与断言等值归属。 */
    fun boundaryTable(): List<Pair<StepTier, LongRange>> {
        return StepTier.values().map { tier ->
            tier to (tier.minSlips..tier.maxSlips)
        }
    }

    /** 边界相邻点：返回各阶上界与下一阶下界，校验等值归属写死。 */
    fun boundaryEdges(): List<Pair<Long, Long>> {
        val ordered = StepTier.values().asList()
        return ordered.zipWithNext { a, b -> a.maxSlips to b.minSlips }
    }

    /**
     * 等值归属锚点：相邻两阶的切分枚数成对列出。
     *
     * 左值归前一阶，右值归后一阶；例如 9 归册、10 归卷，写死不改。
     */
    fun equalityAnchors(): List<Triple<Long, StepTier, StepTier>> {
        val ordered = StepTier.values().asList()
        return ordered.zipWithNext { a, b -> Triple(a.maxSlips, a, b) }
    }

    /** 某枚数是否落在指定阶闭区间内；越界输入返回 false。 */
    fun contains(count: Long, tier: StepTier): Boolean {
        return count >= tier.minSlips && count <= tier.maxSlips
    }

    /** 上一阶：单简之前为空；供次第推演，不跨到越界档。 */
    fun previous(tier: StepTier): StepTier? {
        val index = StepTier.values().indexOf(tier)
        return if (index <= 0) null else StepTier.values()[index - 1]
    }

    /** 下一阶：箧之后为空；阶次只进不出。 */
    fun next(tier: StepTier): StepTier? {
        val index = StepTier.values().indexOf(tier)
        val values = StepTier.values()
        return if (index >= values.size - 1) null else values[index + 1]
    }

    /** 结果到人话描述：成形给阶名与区间，越界给错误标签。 */
    fun describe(result: StepResult): String {
        return if (result.isValid) {
            "${result.slipCount} 枚，属${result.tierLabel}（${result.lowerBound}–${result.upperBound}）"
        } else {
            "未定：${result.errorLabel}（${result.message}）"
        }
    }

    /** 批次描述清单：逐条转文案，便于落表或播报。 */
    fun describeBatch(results: List<StepResult>): List<String> {
        return results.map { describe(it) }
    }

    /** 阶区间：直接带出闭区间，供边界展示与断言。 */
    fun tierRange(tier: StepTier): LongRange {
        return tier.minSlips..tier.maxSlips
    }

    /** 五阶名目清单：按枚举先后，供界面排序展示。 */
    fun allLabels(): List<String> {
        return StepTier.values().map { it.label }
    }

    /** 两阶是否相邻：等次前后相接为邻，单简与箧不相邻。 */
    fun isAdjacent(a: StepTier, b: StepTier): Boolean {
        val indexA = StepTier.values().indexOf(a)
        val indexB = StepTier.values().indexOf(b)
        return kotlin.math.abs(indexA - indexB) == 1
    }

    /** 批次成形枚数：只计归阶成功的结果。 */
    fun validCount(results: List<StepResult>): Int {
        return results.count { it.isValid }
    }

    /** 批次越界枚数：归阶失败单列。 */
    fun invalidCount(results: List<StepResult>): Int {
        return results.count { !it.isValid }
    }

    /** 越界结果对象：tier 留空，边界记 0，错误码与文案随对象返回。 */
    private fun fail(count: Long, code: Int, message: String): StepResult {
        return StepResult(
            tier = null,
            slipCount = count,
            lowerBound = 0L,
            upperBound = 0L,
            errorCode = code,
            message = message
        )
    }
}
