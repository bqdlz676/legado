package io.legado.app.core.host.paibanblank

/**
 * 空态兜底统计层：对一批 [PaibanBlankOutcome] 做类别分桶、修复率与有效率汇总。
 * 口径：命中兜底的条目计入对应类别；有效条目单独计数。空输入返回全零确定对象。
 */
class PaibanBlankStats {

    /** 汇总结果。 */
    data class Summary(
        val total: Int,
        val validCount: Int,
        val recoveredCount: Int,
        val recoveredRatio: Double,
        val byKind: Map<PaibanBlankKind, Int>,
        val byCode: Map<Int, Int>
    ) {
        /** 空批次判定。 */
        val isEmpty: Boolean get() = total == 0

        /** 有效占比：空批次记 0。 */
        val validRatio: Double
            get() = if (total == 0) 0.0 else validCount.toDouble() / total
    }

    /** 汇总入口：单遍扫描完成分桶与计数。 */
    fun summarize(outcomes: List<PaibanBlankOutcome>): Summary {
        if (outcomes.isEmpty()) {
            return Summary(0, 0, 0, 0.0, emptyMap(), emptyMap())
        }
        var valid = 0
        var recovered = 0
        val kindBucket = mutableMapOf<PaibanBlankKind, Int>()
        val codeBucket = mutableMapOf<Int, Int>()
        for (o in outcomes) {
            codeBucket[o.code] = (codeBucket[o.code] ?: 0) + 1
            if (o.ok) {
                valid += 1
            } else {
                kindBucket[o.kind] = (kindBucket[o.kind] ?: 0) + 1
            }
            if (o.recovered) {
                recovered += 1
            }
        }
        val ratio = recovered.toDouble() / outcomes.size
        return Summary(
            total = outcomes.size,
            validCount = valid,
            recoveredCount = recovered,
            recoveredRatio = ratio,
            byKind = kindBucket.toMap(),
            byCode = codeBucket.toMap()
        )
    }

    /** 单类别命中次数：未出现返回 0。 */
    fun countOf(summary: Summary, kind: PaibanBlankKind): Int =
        summary.byKind[kind] ?: 0

    /** 修复率档位：供界面判断兜底压力大小。 */
    fun pressureLabel(recoveredRatio: Double): String = when {
        recoveredRatio <= 0.0 -> "无兜底压力"
        recoveredRatio < 0.3 -> "轻度兜底"
        recoveredRatio < 0.7 -> "中度兜底"
        else -> "重度兜底"
    }

    /** 类别中文标签：与枚举 label 对齐，供统计文案直接取用。 */
    fun kindLabel(kind: PaibanBlankKind): String = kind.label

    /** 最高发空态：命中次数最多的类别；无命中返回 null。 */
    fun worstKind(summary: Summary): PaibanBlankKind? =
        summary.byKind.entries.maxByOrNull { it.value }?.key

    /** 已修复条目清单：供留痕复盘哪些输入被兜底救回。 */
    fun recoveredOutcomes(outcomes: List<PaibanBlankOutcome>): List<PaibanBlankOutcome> =
        outcomes.filter { it.recovered }

    /** 兜底压力分：修复率原值，落在 [0,1]，供进度条直接渲染。 */
    fun pressureScore(summary: Summary): Double = summary.recoveredRatio

    /** 类别序列：按输入顺序记录命中类别，有效条目记 null 占位。 */
    fun kindSequence(outcomes: List<PaibanBlankOutcome>): List<PaibanBlankKind?> =
        outcomes.map { if (it.ok) null else it.kind }

    /** 错误码到类别反查：未知码返回通用文案。 */
    fun labelOfCode(code: Int): String =
        PaibanBlankKind.byCode(code)?.label ?: "未知空态"
}
