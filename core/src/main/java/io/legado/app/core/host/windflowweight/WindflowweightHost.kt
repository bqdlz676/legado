package io.legado.app.core.host.windflowweight

/**
 * 双权重排序入口：按扇面面积与工时批量份额加权求和，输出 TopK 与逐条贡献分解。
 * 设计取向：纯函数；非法条目（负值、NaN、无穷）剔除并计数；同分得按 id 升序回退，结果可复现。
 */
class WindflowweightHost {

    // 主排序：先筛合法条目，再算两段合计与份额，加权得分后降序，最后截 TopK。
    fun rank(
        entries: List<FanEntry>,
        scheme: WeightScheme,
        topK: Int
    ): WindflowweightModel {
        val valid = ArrayList<FanEntry>()
        var invalid = 0

        for (entry in entries) {
            if (isUsable(entry)) {
                valid.add(entry)
            } else {
                invalid += 1
            }
        }

        var totalArea = 0.0
        var totalLabor = 0.0
        for (entry in valid) {
            totalArea += entry.area
            totalLabor += entry.labor
        }

        // 逐条算份额与得分；合计为零时份额落零，守住除零，空批也不产生 NaN。
        val scored = ArrayList<RankEntry>()
        var rank = 1
        for (entry in valid) {
            val areaShare = if (totalArea > 0.0) entry.area / totalArea else 0.0
            val laborShare = if (totalLabor > 0.0) entry.labor / totalLabor else 0.0
            val score = scheme.areaWeight * areaShare + scheme.laborWeight * laborShare
            scored.add(
                RankEntry(
                    id = entry.id,
                    score = score,
                    areaShare = areaShare,
                    laborShare = laborShare,
                    rank = rank
                )
            )
            rank += 1
        }

        // 降序：得分高者在前；并列时 id 字典序升序，保证两次排序结果一致。
        val sorted = scored.sortedWith(
            compareByDescending<RankEntry> { it.score }.thenBy { it.id }
        )

        // 重新写名次：排序后名次才与队列对齐；TopK 截段时 K 非法回落取全部。
        val renumbered = ArrayList<RankEntry>()
        var index = 1
        for (entry in sorted) {
            renumbered.add(entry.copy(rank = index))
            index += 1
        }

        val limit = normalizeK(topK, renumbered.size)
        val top = renumbered.take(limit)

        return WindflowweightModel(
            scheme = scheme,
            entries = top,
            invalidCount = invalid,
            totalArea = totalArea,
            totalLabor = totalLabor
        )
    }

    // 单条目得分分解：给外部复核用；合计为零时份额落零。
    fun decompose(entry: FanEntry, totalArea: Double, totalLabor: Double, scheme: WeightScheme): RankEntry {
        val areaShare = if (totalArea > 0.0) entry.area / totalArea else 0.0
        val laborShare = if (totalLabor > 0.0) entry.labor / totalLabor else 0.0
        val score = scheme.areaWeight * areaShare + scheme.laborWeight * laborShare
        return RankEntry(entry.id, score, areaShare, laborShare, 0)
    }

    // K 值归一：K ≤ 0 视为不取截段（回全部）；K 超过条目数回条目数。
    private fun normalizeK(k: Int, size: Int): Int {
        if (k <= 0) return size
        return if (k > size) size else k
    }

    // 合法判定：口径下沉到 FanEntry.isUsable，Host 只做批量过滤，避免两处规则漂移。
    private fun isUsable(entry: FanEntry): Boolean {
        return entry.isUsable()
    }

    // 份额推算：单项值除以批量合计；合计为零回落零，守住除零。
    fun shareOf(value: Double, sum: Double): Double {
        if (sum <= 0.0) return 0.0
        return value / sum
    }

    // 单条目得分：给定两段合计与方案，回写份额与合成得分；供逐条对账复核。
    fun scoreOf(
        entry: FanEntry,
        totalArea: Double,
        totalLabor: Double,
        scheme: WeightScheme
    ): RankEntry {
        val areaShare = shareOf(entry.area, totalArea)
        val laborShare = shareOf(entry.labor, totalLabor)
        val score = scheme.areaWeight * areaShare + scheme.laborWeight * laborShare
        return RankEntry(entry.id, score, areaShare, laborShare, 0)
    }

    // 按文案取方案：未知名目回落均衡方案，保证调用方拿到确定枚举而不是 null。
    fun schemeOf(label: String): WeightScheme {
        return if (label == WeightScheme.WIND_FIRST.label) {
            WeightScheme.WIND_FIRST
        } else {
            WeightScheme.BALANCED
        }
    }

    // 批量挑合法条目：排序与统计共用过滤结果，脏条目计数由调用方另行归集。
    fun validEntries(entries: List<FanEntry>): List<FanEntry> {
        val out = ArrayList<FanEntry>()
        for (entry in entries) {
            if (entry.isUsable()) {
                out.add(entry)
            }
        }
        return out
    }

    // 非法条目占比：脏条目数除以批量总数；空批回落零，分母先判零。
    fun invalidRate(entries: List<FanEntry>): Double {
        if (entries.isEmpty()) return 0.0
        val invalid = entries.size - validEntries(entries).size
        return invalid.toDouble() / entries.size
    }
}
