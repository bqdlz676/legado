package io.legado.app.core.host.canopytopblank

import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.isNaN

/**
 * 兜底宿主：分类 → 给确定兜底对象 → 出结果。
 * 纯函数，不抛异常；任何输入路径都返回非 null 的 BlankResult。
 */
class CanopytopblankHost {

    /** 主入口：六类输入各走各的兜底分支，正常输入原样给缺省推算值。 */
    fun resolve(input: BlankInput): BlankResult {
        val defect = defectOf(input)
        val fallback = defaultFallback()
        return BlankResult(
            code = codeOf(defect),
            defect = defect,
            fallback = fallback,
            message = messageOf(defect),
        )
    }

    /**
     * 缺陷分类，优先级自上而下写死。
     * 为什么 NaN 排最前：NaN 与任何值比较都为 false，若先判区间会漏判；
     * 空骨、零半径、负杆是明确的退化形态，先于量级判定；极巨与极微最后按区间收口。
     */
    fun defectOf(input: BlankInput): BlankDefect {
        if (input.radius.isNaN() || input.rodLength.isNaN()) {
            return BlankDefect.ALL_NAN
        }
        if (input.ribs <= 0) {
            return BlankDefect.EMPTY_RIBS
        }
        if (input.radius == 0.0) {
            return BlankDefect.ZERO_RADIUS
        }
        if (input.rodLength < 0.0) {
            return BlankDefect.NEGATIVE_ROD
        }
        if (isOversized(input)) {
            return BlankDefect.OVERSIZED
        }
        if (isUndersized(input)) {
            return BlankDefect.UNDERSIZED
        }
        return BlankDefect.NONE
    }

    /** 极巨：任一参数超过规格上限。 */
    private fun isOversized(input: BlankInput): Boolean =
        input.ribs > BlankSpec.RIBS_MAX ||
            input.radius > BlankSpec.RADIUS_MAX ||
            input.rodLength > BlankSpec.ROD_MAX

    /** 极微：任一参数低于规格下限；零与负值已在前面分支收口，此处只判偏小。 */
    private fun isUndersized(input: BlankInput): Boolean =
        input.ribs < BlankSpec.RIBS_MIN ||
            input.radius < BlankSpec.RADIUS_MIN ||
            input.rodLength < BlankSpec.ROD_MIN

    /** 兜底缺省：固定八骨、半径 0.30、杆长 0.60；面积与用纸由缺省半径推算。 */
    fun defaultFallback(): BlankFallback {
        val area = PI * BlankSpec.FALLBACK_RADIUS * BlankSpec.FALLBACK_RADIUS
        val papers = ceil(area / BlankSpec.SHEET_AREA).toInt().coerceAtLeast(1)
        return BlankFallback(
            ribs = BlankSpec.FALLBACK_RIBS,
            radius = BlankSpec.FALLBACK_RADIUS,
            rodLength = BlankSpec.FALLBACK_ROD,
            area = area,
            paperCount = papers,
        )
    }

    /** 兜底对象是否落在工艺区间内：兜底数值的自检口径。 */
    fun isFallbackValid(fallback: BlankFallback): Boolean =
        BlankSpec.ribsInRange(fallback.ribs) &&
            BlankSpec.radiusInRange(fallback.radius) &&
            BlankSpec.rodInRange(fallback.rodLength)

    /** 缺陷类别与错误码一一对应，便于上层按码分流。 */
    private fun codeOf(defect: BlankDefect): Int = when (defect) {
        BlankDefect.EMPTY_RIBS -> BlankErrorCode.EMPTY_RIBS
        BlankDefect.ZERO_RADIUS -> BlankErrorCode.ZERO_RADIUS
        BlankDefect.NEGATIVE_ROD -> BlankErrorCode.NEGATIVE_ROD
        BlankDefect.ALL_NAN -> BlankErrorCode.ALL_NAN
        BlankDefect.OVERSIZED -> BlankErrorCode.OVERSIZED
        BlankDefect.UNDERSIZED -> BlankErrorCode.UNDERSIZED
        BlankDefect.NONE -> BlankErrorCode.OK
    }

    private fun messageOf(defect: BlankDefect): String = when (defect) {
        BlankDefect.EMPTY_RIBS -> "空伞骨，已用缺省八骨兜底"
        BlankDefect.ZERO_RADIUS -> "零半径，已用缺省半径兜底"
        BlankDefect.NEGATIVE_ROD -> "负伞杆长，已用缺省杆长兜底"
        BlankDefect.ALL_NAN -> "参数全 NaN，已用整套缺省值兜底"
        BlankDefect.OVERSIZED -> "参数极巨超限，已压回常规范畴兜底"
        BlankDefect.UNDERSIZED -> "参数极微低于下限，已抬到常规范畴兜底"
        BlankDefect.NONE -> "输入正常，未触发兜底"
    }

    /** 缺陷目录：六类兜底加无缺陷项，类别、标签、错误码、口径一一对应。 */
    fun catalog(): List<BlankCatalog> = listOf(
        BlankCatalog(BlankDefect.EMPTY_RIBS, "空伞骨", BlankErrorCode.EMPTY_RIBS, "骨数为零或负，补八骨"),
        BlankCatalog(BlankDefect.ZERO_RADIUS, "零半径", BlankErrorCode.ZERO_RADIUS, "半径为零，补缺省半径"),
        BlankCatalog(BlankDefect.NEGATIVE_ROD, "负伞杆长", BlankErrorCode.NEGATIVE_ROD, "杆长为负，补缺省杆长"),
        BlankCatalog(BlankDefect.ALL_NAN, "参数全 NaN", BlankErrorCode.ALL_NAN, "整套缺省值兜底"),
        BlankCatalog(BlankDefect.OVERSIZED, "极巨超限", BlankErrorCode.OVERSIZED, "压回常规范畴"),
        BlankCatalog(BlankDefect.UNDERSIZED, "极微低于下限", BlankErrorCode.UNDERSIZED, "抬到常规范畴"),
        BlankCatalog(BlankDefect.NONE, "无缺陷", BlankErrorCode.OK, "输入正常"),
    )

    /** 批量兜底：逐条独立分类，单条异常输入不拖累其余条目。 */
    fun batchResolve(inputs: List<BlankInput>): List<BlankResult> =
        inputs.map { resolve(it) }

    /** 派生视图：是否触发兜底与兜底三要素，供占位渲染直出。 */
    fun view(result: BlankResult): BlankView = BlankView(
        defect = result.defect,
        triggered = !result.ok,
        fallbackRibs = result.fallback.ribs,
        fallbackRadius = result.fallback.radius,
        fallbackRod = result.fallback.rodLength,
    )

    /** 一条一句话注记：缺陷标签加兜底口径。 */
    fun describe(result: BlankResult): String = "${result.defect.label}｜${result.message}"

    /** 缺陷标签直取；无缺陷返回「正常」。 */
    fun defectLabel(defect: BlankDefect): String = defect.label

    /** 缺省骨数：供占位渲染直接取用。 */
    fun fallbackRibs(): Int = BlankSpec.FALLBACK_RIBS

    /** 缺省半径：供占位渲染直接取用。 */
    fun fallbackRadius(): Double = BlankSpec.FALLBACK_RADIUS

    /** 缺省杆长：供占位渲染直接取用。 */
    fun fallbackRod(): Double = BlankSpec.FALLBACK_ROD

    /** 缺省伞面面积：由缺省半径推算，供占位卡片直出。 */
    fun fallbackArea(): Double = defaultFallback().area

    /** 缺省用纸数：由缺省面积向上取整，至少一张。 */
    fun fallbackPaper(): Int = defaultFallback().paperCount

    /** 缺陷目录条目数：六类缺陷加无缺陷共七项。 */
    fun catalogSize(): Int = catalog().size

    /** 输入是否触发兜底：正常返回 false，其余六类返回 true。 */
    fun hasDefect(input: BlankInput): Boolean = defectOf(input) != BlankDefect.NONE

    /** 输入是否正常：与 hasDefect 互为反义，便于正面条件直写。 */
    fun isNormal(input: BlankInput): Boolean = !hasDefect(input)

    /** 兜底三要素打包：骨数、半径、杆长，供一次性占位取用。 */
    fun fallbackTuple(): Triple<Int, Double, Double> = Triple(
        BlankSpec.FALLBACK_RIBS,
        BlankSpec.FALLBACK_RADIUS,
        BlankSpec.FALLBACK_ROD,
    )

    /** 一组结果中正常条目的条数。 */
    fun normalCount(results: List<BlankResult>): Int = results.count { it.ok }

    /** 由一组结果汇总统计：逐条并入空快照。 */
    fun summarize(results: List<BlankResult>): BlankStats {
        var stats = BlankStats.Empty
        for (result in results) {
            stats = record(stats, toSample(result))
        }
        return stats
    }

    /** 累计统计：按缺陷类别计数，成功（NONE）单列为 okCount。 */
    fun record(stats: BlankStats, sample: BlankSample): BlankStats {
        val counts = stats.defectCounts.toMutableList()
        val index = BlankDefect.values().indexOf(sample.defect)
        if (index >= 0) {
            counts[index] = counts[index] + 1
        }
        val okDelta = if (sample.ok) 1 else 0
        return stats.copy(
            samples = stats.samples + 1,
            okCount = stats.okCount + okDelta,
            defectCounts = counts,
            fallbackCount = stats.fallbackCount + if (sample.ok) 0 else 1,
        )
    }

    /** 由结果构造统计样本。 */
    fun toSample(result: BlankResult): BlankSample = BlankSample(
        defect = result.defect,
        ok = result.ok,
    )
}
