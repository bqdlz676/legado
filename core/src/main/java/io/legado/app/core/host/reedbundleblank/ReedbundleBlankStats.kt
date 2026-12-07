package io.legado.app.core.host.reedbundleblank

/**
 * 六种兜底场景的覆盖度统计（Stats 层）。
 *
 * 用途：一批兜底结果里六类场景是否都出现过、修复条数占多少、兜底面积均值多少。
 */
data class BlankKindStat(
    val kind: BlankKind,
    val count: Int
)

data class BlankStats(
    val total: Int,
    val repairedCount: Int,
    val avgFallbackArea: Double,
    val kindsPresent: List<BlankKind>,
    val allSixCovered: Boolean,
    val perKind: List<BlankKindStat>
)

class ReedbundleBlankStatsHost {

    /** 汇总一批兜底结果。 */
    fun summarize(results: List<BlankResult>): BlankStats {
        val total = results.size
        var repaired = 0
        var areaSum = 0.0
        val counts = HashMap<BlankKind, Int>()

        for (r in results) {
            if (r.repaired) {
                repaired += 1
            }
            areaSum += r.fallbackAreaCm2
            counts[r.kind] = (counts[r.kind] ?: 0) + 1
        }

        val perKind = BlankKind.all().map { kind ->
            BlankKindStat(kind, counts[kind] ?: 0)
        }
        val present = BlankKind.all().filter { (counts[it] ?: 0) > 0 }
        val avgArea = if (total > 0) areaSum / total else 0.0

        return BlankStats(
            total = total,
            repairedCount = repaired,
            avgFallbackArea = avgArea,
            kindsPresent = present,
            allSixCovered = present.size == BlankKind.all().size,
            perKind = perKind
        )
    }

    /** 修复比例：已修复条数 ÷ 总条数；空批记 0，禁除零。 */
    fun repairRatio(results: List<BlankResult>): Double {
        if (results.isEmpty()) {
            return 0.0
        }
        val repaired = results.count { it.repaired }
        return repaired.toDouble() / results.size
    }

    /** 单条处置状态映射：repaired 为真记已修复，否则记原样保留。 */
    fun stateOf(result: BlankResult): RepairState =
        if (result.repaired) RepairState.REPAIRED else RepairState.AS_IS

    /** 出现过的场景中文名列表，按六类固定顺序排。 */
    fun presentLabels(results: List<BlankResult>): List<String> {
        val presentKinds = results.map { it.kind }.toSet()
        return BlankKind.all().filter { presentKinds.contains(it) }.map { it.label }
    }

    /** 样例规格折算为口径表：键为口径名，值为样例数值，便于落表展示。 */
    fun specMap(spec: FallbackSpec): Map<String, Double> = mapOf(
        "widthCm" to spec.widthCm,
        "lengthCm" to spec.lengthCm,
        "stemDiameterMm" to spec.stemDiameterMm,
        "areaCm2" to spec.areaCm2,
        "stemLengthCm" to spec.stemLengthCm
    )

    /** 覆盖度直取：六类场景是否全部出现过。 */
    fun coverage(stats: BlankStats): Boolean = stats.allSixCovered

    /** 兜底样例行数（直取规格，便于上层不读常量名）。 */
    fun sampleRowCount(spec: FallbackSpec): Int = spec.rowCount

    /** 兜底样例面积（直取规格口径）。 */
    fun sampleArea(spec: FallbackSpec): Double = spec.areaCm2

    /** 兜底样例是否为可用规模：面积、行数、用料三项都满足下限。 */
    fun sampleUsable(spec: FallbackSpec): Boolean =
        spec.areaCm2 > 0.0 && spec.rowCount >= 1 && spec.stemLengthCm > 0.0
}
