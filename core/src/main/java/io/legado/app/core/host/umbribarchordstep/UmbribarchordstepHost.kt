package io.legado.app.core.host.umbribarchordstep

import kotlin.math.PI
import kotlin.math.isNaN
import kotlin.math.maxOf
import kotlin.math.minOf

/**
 * 分阶宿主：校验 → 算间距 → 落阶 → 出结果。
 * 纯函数，不持可变状态；同一输入多次调用结果一致。
 */
class UmbribarchordstepHost {

    /** 主入口：返回带错误码的确定结果，全程不抛异常。 */
    fun compute(input: StepInput): StepResult {
        val code = validate(input)
        if (code != StepErrorCode.OK) {
            return StepResult(code, 0, "", 0.0, 0.0, 0.0, messageFor(code))
        }
        val spacing = spacing(input.radius, input.ribs)
        val stage = classify(spacing)
        val band = bandOf(stage)
        return StepResult(
            code = StepErrorCode.OK,
            stageIndex = stage,
            stageName = band.name,
            spacing = spacing,
            bandLo = band.lo,
            bandHi = band.hi,
            message = "落入第 ${stage} 阶 ${band.name}",
        )
    }

    /**
     * 校验：先拦 NaN，再拦骨数与半径；顺序不能反，否则 NaN 比较失真。
     */
    private fun validate(input: StepInput): Int {
        if (input.radius.isNaN()) {
            return StepErrorCode.NAN_INPUT
        }
        if (!StepSpec.ribsInRange(input.ribs)) {
            return StepErrorCode.RIBS_INVALID
        }
        if (!StepSpec.radiusInRange(input.radius)) {
            return StepErrorCode.RADIUS_INVALID
        }
        return StepErrorCode.OK
    }

    private fun messageFor(code: Int): String = when (code) {
        StepErrorCode.RIBS_INVALID -> "伞骨数越界，应在 ${StepSpec.RIBS_MIN}–${StepSpec.RIBS_MAX} 之间"
        StepErrorCode.RADIUS_INVALID -> "伞面半径越界，应在 ${StepSpec.RADIUS_MIN}–${StepSpec.RADIUS_MAX} 米之间"
        StepErrorCode.NAN_INPUT -> "输入含 NaN，无法分阶"
        else -> "未知错误"
    }

    /**
     * 伞缘弧向间距：2*PI*radius/ribs。
     * 骨数经校验 ≥4，分母不为零；半径为正，间距为正。
     */
    fun spacing(radius: Double, ribs: Int): Double {
        if (ribs <= 0 || radius <= 0.0) {
            return 0.0
        }
        return 2.0 * PI * radius / ribs
    }

    /**
     * 落阶判定。
     * 边界归属：上界归低阶——spacing 恰等于边界值时进入先命中的低阶分支。
     * when 自上而下短路，<= 边界即归入当前阶，等值归属由此写死。
     */
    fun classify(spacing: Double): Int = when {
        spacing <= StepSpec.BOUNDARY_1 -> 1
        spacing <= StepSpec.BOUNDARY_2 -> 2
        spacing <= StepSpec.BOUNDARY_3 -> 3
        spacing <= StepSpec.BOUNDARY_4 -> 4
        else -> 5
    }

    /** 五档区间目录：供上层展示分阶边界与闭合口径，不参与计算分支。 */
    fun catalog(): List<StepBand> = listOf(
        StepBand(1, StepSpec.STAGES[0], 0.0, StepSpec.BOUNDARY_1, true),
        StepBand(2, StepSpec.STAGES[1], StepSpec.BOUNDARY_1, StepSpec.BOUNDARY_2, true),
        StepBand(3, StepSpec.STAGES[2], StepSpec.BOUNDARY_2, StepSpec.BOUNDARY_3, true),
        StepBand(4, StepSpec.STAGES[3], StepSpec.BOUNDARY_3, StepSpec.BOUNDARY_4, true),
        StepBand(5, StepSpec.STAGES[4], StepSpec.BOUNDARY_4, StepSpec.BOUNDARY_4, false),
    )

    /** 取指定阶（从 1 起）的区间描述；越界返回第 1 阶兜底档。 */
    fun bandOf(stage: Int): StepBand {
        val list = catalog()
        val index = if (stage in 1..list.size) stage - 1 else 0
        return list[index]
    }

    /** 输入是否整体合法：供上层快速过滤，不产生结果对象。 */
    fun isValid(input: StepInput): Boolean = validate(input) == StepErrorCode.OK

    /** 档中位线：闭合档取上下界均值；第 5 档上不封顶，借上一档档宽补出参考中位线。 */
    fun bandCenter(band: StepBand): Double {
        if (band.closedUpper) {
            return (band.lo + band.hi) / 2.0
        }
        val step = StepSpec.BOUNDARY_4 - StepSpec.BOUNDARY_3
        return band.hi + step / 2.0
    }

    /**
     * 松紧判读：间距相对档中位线的比例低于七成记偏紧，高于三成记偏松，其余适中。
     * 阈值写死在 Spec，避免不同调用方各取一套口径。
     */
    fun fitOf(spacing: Double, band: StepBand): String {
        val center = bandCenter(band)
        if (center <= 0.0) {
            return "适中"
        }
        val ratio = spacing / center
        return when {
            ratio <= StepSpec.TIGHT_RATIO -> "偏紧"
            ratio >= StepSpec.LOOSE_RATIO -> "偏松"
            else -> "适中"
        }
    }

    /** 派生视图：把落阶结果与档中位线、松紧判读合并；非法输入返回全零视图。 */
    fun view(input: StepInput): StepView {
        val result = compute(input)
        if (!result.ok) {
            return StepView(0, 0.0, 0.0, 0.0, "未知")
        }
        val band = bandOf(result.stageIndex)
        val center = bandCenter(band)
        val deviation = if (center > 0.0) result.spacing / center - 1.0 else 0.0
        return StepView(
            stageIndex = result.stageIndex,
            spacing = result.spacing,
            bandCenter = center,
            deviation = deviation,
            fit = fitOf(result.spacing, band),
        )
    }

    /** 按阶号取阶名，越界返回「未知」，不给空串。 */
    fun stageNameOf(index: Int): String =
        if (index in 1..StepSpec.STAGES.size) StepSpec.STAGES[index - 1] else "未知"

    /** 一档一句话注记：阶名、间距、松紧判读，便于日志与卡片直出。 */
    fun describe(input: StepInput): String {
        val result = compute(input)
        if (!result.ok) {
            return result.message
        }
        val view = view(input)
        return "${result.stageName}｜间距 ${"%.4f".format(result.spacing)}｜${view.fit}"
    }

    /** 批量分阶：逐条独立判定，单条非法不拖累其余条目。 */
    fun batchClassify(inputs: List<StepInput>): List<StepResult> =
        inputs.map { compute(it) }

    /** 由一组结果汇总统计：逐条并入空快照，失败样本不刷新间距极值。 */
    fun summarize(results: List<StepResult>): StepStats {
        var stats = StepStats.Empty
        for (result in results) {
            stats = record(stats, toSample(result))
        }
        return stats
    }

    /**
     * 累计统计：成功样本按阶入列，失败样本只计失败数。
     * 纯函数更新，不改写旧快照；间距极值在有成功样本时才刷新。
     */
    fun record(stats: StepStats, sample: StepSample): StepStats {
        val failDelta = if (sample.ok) 0 else 1
        val stageCounts = stats.perStage.toMutableList()
        if (sample.ok && sample.stageIndex in 1..StepSpec.STAGES.size) {
            stageCounts[sample.stageIndex - 1] = stageCounts[sample.stageIndex - 1] + 1
        }
        val nextMin = when {
            !sample.ok -> stats.minSpacing
            stats.samples == 0 -> sample.spacing
            else -> minOf(stats.minSpacing, sample.spacing)
        }
        val nextMax = when {
            !sample.ok -> stats.maxSpacing
            stats.samples == 0 -> sample.spacing
            else -> maxOf(stats.maxSpacing, sample.spacing)
        }
        val spacingDelta = if (sample.ok) sample.spacing else 0.0
        return stats.copy(
            samples = stats.samples + 1,
            failCount = stats.failCount + failDelta,
            perStage = stageCounts,
            minSpacing = nextMin,
            maxSpacing = nextMax,
            totalSpacing = stats.totalSpacing + spacingDelta,
        )
    }

    /** 由结果条目构造统计样本。 */
    fun toSample(result: StepResult): StepSample = StepSample(
        spacing = result.spacing,
        stageIndex = result.stageIndex,
        ok = result.ok,
    )
}
