package io.legado.app.core.host.lipchipblank

/**
 * 兜底批次统计宿主。
 * 口径：统计六类兜底对象的分布与回收率；空列表返回零值确定对象，禁止除零。
 */

/**
 * 兜底批次聚合结果。
 * @param totalCount 兜底对象总数
 * @param recoveredCount 已安全回收（非 null、派生量零值）的对象数
 * @param caseCounts 各场景条目数，键为兜底场景
 * @param blankRate 兜底占比：回收数 / 总数；空批次为 0
 * @param distinctCases 批次中出现过的场景数
 */
data class LipChipBlankStatsSummary(
    val totalCount: Int,
    val recoveredCount: Int,
    val caseCounts: Map<BlankCase, Int>,
    val blankRate: Double,
    val distinctCases: Int
)

object LipChipBlankStats {

    /** 全场景空计数表，保证六类键位齐全。 */
    private fun emptyCounts(): Map<BlankCase, Int> =
        BlankCase.values().associateWith { 0 }

    /**
     * 批次聚合主入口。
     * 为什么空批提前返回：六类计数表先补零位，占比分母为零不外溢；回收判定统一走 Host 的 isRecovered，口径不在两处各写。
     */
    fun summarize(blanks: List<LipChipBlank>): LipChipBlankStatsSummary {
        val total = blanks.size
        if (total == 0) {
            return LipChipBlankStatsSummary(
                totalCount = 0,
                recoveredCount = 0,
                caseCounts = emptyCounts(),
                blankRate = 0.0,
                distinctCases = 0
            )
        }
        val recovered = blanks.count { LipChipBlankHost.isRecovered(it) }
        val counts: MutableMap<BlankCase, Int> = emptyCounts().toMutableMap()
        blanks.forEach { counts[it.caseCode] = (counts[it.caseCode] ?: 0) + 1 }
        val distinct = counts.count { it.value > 0 }
        return LipChipBlankStatsSummary(
            totalCount = total,
            recoveredCount = recovered,
            caseCounts = counts,
            blankRate = recovered.toDouble() / total,
            distinctCases = distinct
        )
    }

    /** 指定场景的兜底条数；空批次返回 0。 */
    fun countOf(blanks: List<LipChipBlank>, case: BlankCase): Int =
        blanks.count { it.caseCode == case }

    /** 批次是否六类场景齐全；用于兜底覆盖度自检。 */
    fun coversAllCases(blanks: List<LipChipBlank>): Boolean =
        BlankCase.values().all { expected -> blanks.any { it.caseCode == expected } }

    /** 批次内是否存在派生量未回退零值的异常兜底；正常应全部为零值。 */
    fun anyDerivativeLeak(blanks: List<LipChipBlank>): Boolean =
        blanks.any { !LipChipBlankHost.hasZeroDerived(it) }

    /** 各场景占比表；空批次六类全 0，避免除零。 */
    fun caseShare(blanks: List<LipChipBlank>): Map<BlankCase, Double> {
        if (blanks.isEmpty()) return BlankCase.values().associateWith { 0.0 }
        return BlankCase.values().associateWith { case ->
            blanks.count { it.caseCode == case }.toDouble() / blanks.size
        }
    }

    /** 六类场景覆盖清单：逐类标注批次中是否出现，供兜底覆盖度逐项核对。 */
    fun coverageChecklist(blanks: List<LipChipBlank>): Map<BlankCase, Boolean> =
        BlankCase.values().associateWith { expected ->
            blanks.any { it.caseCode == expected }
        }

    /** 批次留痕口径均值；空批次回退 0，供对照异常尺寸偏离常态的幅度。 */
    fun averageRecordedMouth(blanks: List<LipChipBlank>): Double {
        if (blanks.isEmpty()) return 0.0
        return blanks.sumOf { it.mouth } / blanks.size
    }

    /** 批次中出现过的场景描述文案，按枚举顺序排列；报告列示兜底成因时取用。 */
    fun recordedDescriptions(blanks: List<LipChipBlank>): List<String> =
        BlankCase.values()
            .filter { expected -> blanks.any { it.caseCode == expected } }
            .map { BlankDescriptions.of(it) }

    /** 批次留痕洗深均值；空批次回退 0。 */
    fun averageRecordedDepth(blanks: List<LipChipBlank>): Double {
        if (blanks.isEmpty()) return 0.0
        return blanks.sumOf { it.depth } / blanks.size
    }

    /** 批次留痕腹径均值；空批次回退 0。 */
    fun averageRecordedBelly(blanks: List<LipChipBlank>): Double {
        if (blanks.isEmpty()) return 0.0
        return blanks.sumOf { it.belly } / blanks.size
    }

    /** 非空洗身条数：除 EMPTY_BODY 外的兜底都算带尺寸留痕。 */
    fun nonEmptyBodyCount(blanks: List<LipChipBlank>): Int =
        blanks.count { it.caseCode != BlankCase.EMPTY_BODY }

    /** 负深度留痕条数：单独统计深度方向异常，供瑕疵批次复核。 */
    fun negativeDepthCount(blanks: List<LipChipBlank>): Int =
        blanks.count { it.depth < 0.0 }

    /** 批次出现过的错误码种数；空批次为 0，用于兜底类型覆盖度旁证。 */
    fun distinctErrorCodes(blanks: List<LipChipBlank>): Int =
        blanks.map { it.errorCode }.distinct().size
}
