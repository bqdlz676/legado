package io.legado.app.core.host.oilpaperumbrellaform

import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.maxOf
import kotlin.math.minOf
import kotlin.math.sin
import kotlin.math.isNaN

/**
 * 形制量算宿主。
 * 流程：校验 → 量算 → 出结果。先校验后量算，是因为半径为零或骨数为零时
 * 面积与三角函数无定义，必须先拦在边界检查内，杜绝除零与 NaN 扩散。
 * 宿主为纯函数：不持有可变状态，同一输入多次调用结果一致（幂等）。
 */
class OilpaperumbrellaformHost {

    /** 主入口：传入形制输入，返回带错误码的确定结果，全程不抛异常。 */
    fun compute(input: FormInput): FormResult {
        val code = validate(input)
        if (code != FormErrorCode.OK) {
            return FormResult(code, 0.0, 0, 0.0, 0.0, messageFor(code))
        }
        return measure(input.ribs, input.radius)
    }

    /**
     * 边界校验。
     * 顺序：先 NaN（数值未定义），再骨数、半径、杆长。
     * NaN 必须最先判，否则后续区间比较会把 NaN 当成越界，错误码失真。
     */
    private fun validate(input: FormInput): Int {
        if (input.radius.isNaN() || input.rodLength.isNaN()) {
            return FormErrorCode.NAN_INPUT
        }
        if (!FormSpec.ribsInRange(input.ribs)) {
            return FormErrorCode.RIBS_INVALID
        }
        if (!FormSpec.radiusInRange(input.radius)) {
            return FormErrorCode.RADIUS_INVALID
        }
        if (!FormSpec.rodInRange(input.rodLength)) {
            return FormErrorCode.ROD_INVALID
        }
        return FormErrorCode.OK
    }

    /** 错误码对应的人话注记，便于上层与测试断言核对。 */
    private fun messageFor(code: Int): String = when (code) {
        FormErrorCode.RIBS_INVALID -> "伞骨数越界，应在 ${FormSpec.RIBS_MIN}–${FormSpec.RIBS_MAX} 之间"
        FormErrorCode.RADIUS_INVALID -> "伞面半径越界，应在 ${FormSpec.RADIUS_MIN}–${FormSpec.RADIUS_MAX} 米之间"
        FormErrorCode.ROD_INVALID -> "伞杆长越界，应在 ${FormSpec.ROD_MIN}–${FormSpec.ROD_MAX} 米之间"
        FormErrorCode.NAN_INPUT -> "输入含 NaN，无法量算"
        else -> "未知错误"
    }

    /** 量算：骨数与半径已通过校验，此处不再重复防空。 */
    private fun measure(ribs: Int, radius: Double): FormResult {
        val area = canopyArea(radius)
        val papers = paperCount(area)
        val perimeter = foldedPerimeter(ribs, radius)
        val spacing = ribSpacing(radius, ribs)
        return FormResult(
            code = FormErrorCode.OK,
            area = area,
            paperCount = papers,
            foldedPerimeter = perimeter,
            ribSpacing = spacing,
            message = "形制量算完成",
        )
    }

    /** 伞面遮覆面积：正圆投影 PI*r^2。半径由校验保证为正，无除零风险。 */
    fun canopyArea(radius: Double): Double {
        if (radius.isNaN() || radius <= 0.0) {
            return 0.0
        }
        return PI * radius * radius
    }

    /**
     * 需纸张数：面积除以单张纸面积后向上取整。
     * 为什么至少 1 张：哪怕伞面极小，也必须有一张纸成面；取 0 张在工艺上不成立。
     */
    fun paperCount(area: Double): Int {
        if (area <= 0.0) {
            return 1
        }
        val raw = ceil(area / FormSpec.SHEET_AREA).toInt()
        return maxOf(1, raw)
    }

    /**
     * 收拢周长：伞骨内接正 ribs 边形周长 = ribs * 2r * sin(PI/ribs)。
     * 骨数由校验保证 ≥4，PI/ribs 有定义；半径为正时周长为正。
     */
    fun foldedPerimeter(ribs: Int, radius: Double): Double {
        if (ribs <= 0 || radius <= 0.0) {
            return 0.0
        }
        return ribs * 2.0 * radius * sin(PI / ribs)
    }

    /** 伞缘骨间距：2*PI*radius/ribs；骨数或半径非法时记 0，不抛异常。 */
    fun ribSpacing(radius: Double, ribs: Int): Double {
        if (ribs <= 0 || radius <= 0.0) {
            return 0.0
        }
        return 2.0 * PI * radius / ribs
    }

    /**
     * 尺寸档判定：半径小于小档上限归小伞，到中档上限为止归中伞，其余归大伞。
     * 边界值归中档（上界归中档），避免临界伞面在两档间漂移。
     */
    fun sizeOf(radius: Double): FormSize = when {
        radius < FormSpec.RADIUS_SMALL_MAX -> FormSize.SMALL
        radius <= FormSpec.RADIUS_MEDIUM_MAX -> FormSize.MEDIUM
        else -> FormSize.LARGE
    }

    /** 有效遮覆面积：扣除搭边余量；面积非正记 0。 */
    fun effectiveArea(area: Double): Double {
        if (area <= 0.0) {
            return 0.0
        }
        return area * (1.0 - FormSpec.MARGIN_RATIO)
    }

    /**
     * 派生草案：把结果与有效面积、骨间距合并成一份备料对照。
     * 输入非法时返回全零草案，由调用方按 code 区分，不给 null。
     */
    fun draft(input: FormInput): FormDraft {
        val result = compute(input)
        if (!result.ok) {
            return FormDraft(0.0, 0.0, 0, 0.0, 0.0)
        }
        return FormDraft(
            area = result.area,
            effectiveArea = effectiveArea(result.area),
            papers = result.paperCount,
            perimeter = result.foldedPerimeter,
            ribSpacing = result.ribSpacing,
        )
    }

    /** 批量量算：逐条独立校验，互不影响；单条非法不拖累其余条目。 */
    fun batchCompute(inputs: List<FormInput>): List<FormResult> =
        inputs.map { compute(it) }

    /** 由一组结果汇总统计：逐条并入空快照，失败条目面积记 0。 */
    fun summarize(results: List<FormResult>): FormStats {
        var stats = FormStats.Empty
        for (result in results) {
            val sample = FormSample(
                ribs = 0,
                radius = 0.0,
                area = result.area,
                paperCount = result.paperCount,
                ok = result.ok,
            )
            stats = record(stats, sample)
        }
        return stats
    }

    /**
     * 累计统计：把一次量算条目并入旧快照，返回新快照。
     * 纯函数更新，不改写旧对象；面积与用纸极值只在成功样本上刷新。
     */
    fun record(stats: FormStats, sample: FormSample): FormStats {
        val okDelta = if (sample.ok) 1 else 0
        val failDelta = if (sample.ok) 0 else 1
        val nextMinArea = when {
            !sample.ok -> stats.minArea
            stats.samples == 0 -> sample.area
            else -> minOf(stats.minArea, sample.area)
        }
        val nextMaxArea = when {
            !sample.ok -> stats.maxArea
            stats.samples == 0 -> sample.area
            else -> maxOf(stats.maxArea, sample.area)
        }
        val nextMinPaper = when {
            !sample.ok -> stats.minPaperCount
            stats.samples == 0 -> sample.paperCount
            else -> minOf(stats.minPaperCount, sample.paperCount)
        }
        return stats.copy(
            samples = stats.samples + 1,
            okCount = stats.okCount + okDelta,
            failCount = stats.failCount + failDelta,
            totalArea = stats.totalArea + sample.area,
            totalPaperCount = stats.totalPaperCount + sample.paperCount,
            maxPaperCount = maxOf(stats.maxPaperCount, sample.paperCount),
            minArea = nextMinArea,
            maxArea = nextMaxArea,
            minPaperCount = nextMinPaper,
        )
    }

    /** 由结果条目构造统计样本，供 record 使用。 */
    fun toSample(input: FormInput, result: FormResult): FormSample = FormSample(
        ribs = input.ribs,
        radius = input.radius,
        area = result.area,
        paperCount = result.paperCount,
        ok = result.ok,
    )
}
