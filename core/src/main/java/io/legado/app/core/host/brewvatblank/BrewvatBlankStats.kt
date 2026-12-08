package io.legado.app.core.host.brewvatblank

import kotlin.math.PI

/**
 * 兜底汇总 Stats：来源计数、修复比例、修复后器量估算。
 * 纯计算无状态；同一批标本重复汇总结果一致。
 */
class BrewvatBlankStats {

    /** 来源标签回查；不返回 null。 */
    fun labelOf(source: BrewvatBlankSource): String = source.label

    /** 统计被修复的标本数；正常标本不计入。 */
    fun repairedCount(items: List<BrewvatBlankFallback>): Int {
        var count = 0
        for (item in items) if (item.repaired) count += 1
        return count
    }

    /** 按来源归类计数：七种来源固定顺序各占一项，空列表计数全零。 */
    fun sourceDistribution(items: List<BrewvatBlankFallback>): Map<BrewvatBlankSource, Int> {
        val counter = HashMap<BrewvatBlankSource, Int>()
        for (source in BrewvatBlankSource.values()) counter[source] = 0
        for (item in items) {
            counter[item.source] = (counter[item.source] ?: 0) + 1
        }
        return counter
    }

    /** 整批标本是否全部被修复；空列表返回 false，避免把空态误判成全修复。 */
    fun allRepaired(items: List<BrewvatBlankFallback>): Boolean {
        if (items.isEmpty()) return false
        for (item in items) if (!item.repaired) return false
        return true
    }

    /** 按错误码计数，便于核对每类残缺是否都有对应兜底码。 */
    fun errorCodeCount(items: List<BrewvatBlankFallback>): Map<BrewvatBlankErrorCode, Int> {
        val counter = HashMap<BrewvatBlankErrorCode, Int>()
        for (code in BrewvatBlankErrorCode.values()) counter[code] = 0
        for (item in items) {
            counter[item.errorCode] = (counter[item.errorCode] ?: 0) + 1
        }
        return counter
    }

    /**
     * 修复后器量估算：按截锥公式 V = πh/3·(R² + Rr + r²)，与 form 包同口径。
     * 修复值已落在有效区间，估算必为正；入参异常时回落 0.0，不抛异常。
     */
    fun estimateVolumeMl(item: BrewvatBlankFallback): Double {
        if (!item.heightCm.isFinite() || !item.mouthDiameterCm.isFinite() || !item.bellyDiameterCm.isFinite()) {
            return 0.0
        }
        if (item.heightCm <= 0.0 || item.mouthDiameterCm <= 0.0 || item.bellyDiameterCm <= 0.0) {
            return 0.0
        }
        val bellyRadius = item.bellyDiameterCm / 2.0
        val mouthRadius = item.mouthDiameterCm / 2.0
        return PI * item.heightCm / 3.0 * (
            bellyRadius * bellyRadius + bellyRadius * mouthRadius + mouthRadius * mouthRadius
        )
    }

    /** 批量估算总容积；空列表回落 0.0。 */
    fun totalVolumeMl(items: List<BrewvatBlankFallback>): Double {
        var sum = 0.0
        for (item in items) sum += estimateVolumeMl(item)
        return sum
    }

    /** 修复标本占比：修复数 / 总数；空列表回落 0.0。 */
    fun repairedRatio(items: List<BrewvatBlankFallback>): Double {
        if (items.isEmpty()) return 0.0
        return repairedCount(items).toDouble() / items.size
    }

    /** 修复后平均器高；空列表回落 0.0。 */
    fun averageHeight(items: List<BrewvatBlankFallback>): Double {
        if (items.isEmpty()) return 0.0
        var sum = 0.0
        for (item in items) sum += item.heightCm
        return sum / items.size
    }

    /** 修复后平均口径；空列表回落 0.0。 */
    fun averageMouth(items: List<BrewvatBlankFallback>): Double {
        if (items.isEmpty()) return 0.0
        var sum = 0.0
        for (item in items) sum += item.mouthDiameterCm
        return sum / items.size
    }

    /** 修复后平均腹径；空列表回落 0.0。 */
    fun averageBelly(items: List<BrewvatBlankFallback>): Double {
        if (items.isEmpty()) return 0.0
        var sum = 0.0
        for (item in items) sum += item.bellyDiameterCm
        return sum / items.size
    }

    /** 筛出未修复的正常标本；保持入参原序。 */
    fun normalItems(items: List<BrewvatBlankFallback>): List<BrewvatBlankFallback> {
        return items.filter { !it.repaired }
    }

    /** 筛出被修复的标本；保持入参原序。 */
    fun repairedItems(items: List<BrewvatBlankFallback>): List<BrewvatBlankFallback> {
        return items.filter { it.repaired }
    }

    /** 单件修复后平均容积；空列表回落 0.0。 */
    fun averageVolumeMl(items: List<BrewvatBlankFallback>): Double {
        if (items.isEmpty()) return 0.0
        return totalVolumeMl(items) / items.size
    }

    /** 审计行：一件标本一行，带来源、修复标记与修复后三件量，供注记表逐行对照。 */
    data class BrewvatAuditRow(
        val source: BrewvatBlankSource,
        val repaired: Boolean,
        val heightCm: Double,
        val mouthDiameterCm: Double,
        val bellyDiameterCm: Double,
        val volumeMl: Double
    )

    /** 生成批量审计表；容积估算委托 [estimateVolumeMl]，非法标本容积记 0。 */
    fun auditTable(items: List<BrewvatBlankFallback>): List<BrewvatAuditRow> {
        return items.map { item ->
            BrewvatAuditRow(
                source = item.source,
                repaired = item.repaired,
                heightCm = item.heightCm,
                mouthDiameterCm = item.mouthDiameterCm,
                bellyDiameterCm = item.bellyDiameterCm,
                volumeMl = estimateVolumeMl(item)
            )
        }
    }

    /** 全部来源标签清单：固定顺序返回，保证注记表表头口径一致。 */
    fun sourceLabels(): List<String> = BrewvatBlankSource.values().map { it.label }
}
