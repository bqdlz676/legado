package io.legado.app.core.host.combweight

import kotlin.math.isFinite

/**
 * 双权重排序宿主：纯函数，不读系统钟、不做 IO。
 * 归一化在批内做 min-max：两路量纲不同，先拉到 0..1 再加权，避免用量数值大
 * 就天然压过频次；批内无区分度时归一化取 0，分数全部归零再按 id 排。
 */
class CombweightHost {

    /**
     * 排序主入口。
     * 校验顺序：TopK → 空批 → 有限性 → 用量负 → 频次负。
     * 先拦 TopK 与空批，是因为这两类不依赖数值即可归因；有限性先于负性，
     * 防止 NaN 参与大小比较造成误判。
     */
    fun rank(entries: List<CombweightEntry>, scheme: CombScheme, topK: Int): CombweightModel {
        val entryCheck = validateEntries(entries)
        if (topK <= 0) {
            return fail(CombweightCode.InvalidTopK, scheme, topK, "TopK 必须为正整数")
        }
        if (entries.isEmpty()) {
            return fail(CombweightCode.EmptyInput, scheme, topK, "待排序妆品为空")
        }
        if (entryCheck != CombweightCode.Ok) {
            return fail(entryCheck, scheme, topK, messageOf(entryCheck))
        }

        val normUsage = normalize(entries.map { it.usage })
        val normFreq = normalize(entries.map { it.frequency })

        val scored = entries.mapIndexed { index, entry ->
            val nu = normUsage[index]
            val nf = normFreq[index]
            val usageContrib = scheme.usageWeight * nu
            val freqContrib = scheme.freqWeight * nf
            CombweightItem(
                id = entry.id,
                usage = entry.usage,
                frequency = entry.frequency,
                normUsage = nu,
                normFreq = nf,
                usageContrib = usageContrib,
                freqContrib = freqContrib,
                score = usageContrib + freqContrib,
                rank = 0
            )
        }

        // 同分按 id 升序：id 是稳定标识，升序让并列结果可复现，不依赖输入顺序。
        val sorted = scored.sortedWith(
            compareByDescending<CombweightItem> { it.score }.thenBy { it.id }
        ).mapIndexed { index, item -> item.copy(rank = index + 1) }

        val k = if (topK > sorted.size) sorted.size else topK
        val topItems = sorted.take(k)
        val totalScore = sorted.sumOf { it.score }
        val usageShare = if (totalScore == 0.0) 0.0 else {
            sorted.sumOf { it.usageContrib } / totalScore
        }

        return CombweightModel(
            stage = CombweightStage.Ready,
            code = CombweightCode.Ok,
            scheme = scheme,
            topK = k,
            items = sorted,
            topItems = topItems,
            usageShare = usageShare,
            message = "ok"
        )
    }

    /** 同一批条目换口径再排一次：两路权重不同，分数与名次可能反转。 */
    fun rerankWith(otherScheme: CombScheme, base: CombweightModel): CombweightModel {
        val entries = base.items.map { CombweightEntry(it.id, it.usage, it.frequency) }
        return rank(entries, otherScheme, base.topK)
    }

    /** 单条贡献分解直查：两路贡献之和等于总分，供断言与上层核对。 */
    fun decompose(item: CombweightItem): Pair<Double, Double> {
        return item.usageContrib to item.freqContrib
    }

    /** 单条用量路贡献占比：总分归零（批内无区分度）时返 0，不做除零。 */
    fun usageContribRatio(item: CombweightItem): Double {
        if (item.score == 0.0) {
            return 0.0
        }
        return item.usageContrib / item.score
    }

    /** 单条总分占全批比：全批总分归零返 0。 */
    fun shareOf(item: CombweightItem, model: CombweightModel): Double {
        val total = model.items.sumOf { it.score }
        if (total == 0.0) {
            return 0.0
        }
        return item.score / total
    }

    /** 榜首与次席分差：仅一条时分差为 0，供判断领先是否稳固。 */
    fun leadGap(model: CombweightModel): Double {
        if (model.items.size < 2) {
            return 0.0
        }
        return model.items[0].score - model.items[1].score
    }

    /** 按 id 查名次：1 起步，查不到返 -1，不抛。 */
    fun rankOf(id: String, model: CombweightModel): Int {
        return model.items.firstOrNull { it.id == id }?.rank ?: -1
    }

    /** 口径权重直查：返回 (用量权重, 频次权重)，供展示层标注排序口径。 */
    fun weightsFor(scheme: CombScheme): Pair<Double, Double> {
        return scheme.usageWeight to scheme.freqWeight
    }

    /** 再截前 n 条：n 非正或超过榜单时按边界收敛，不抛。 */
    fun recommend(model: CombweightModel, n: Int): List<CombweightItem> {
        if (n <= 0) {
            return emptyList()
        }
        return model.items.take(n)
    }

    private fun normalize(values: List<Double>): List<Double> {
        val min = values.minOrNull() ?: 0.0
        val max = values.maxOrNull() ?: 0.0
        val span = max - min
        if (span == 0.0) {
            return values.map { 0.0 }
        }
        return values.map { (it - min) / span }
    }

    private fun validateEntries(entries: List<CombweightEntry>): CombweightCode {
        if (entries.any { !it.usage.isFinite() || !it.frequency.isFinite() }) {
            return CombweightCode.NonFinite
        }
        if (entries.any { it.usage < 0.0 }) {
            return CombweightCode.InvalidUsage
        }
        if (entries.any { it.frequency < 0.0 }) {
            return CombweightCode.InvalidFreq
        }
        return CombweightCode.Ok
    }

    private fun messageOf(code: CombweightCode): String {
        return when (code) {
            CombweightCode.NonFinite -> "用量或频次含 NaN 或无穷"
            CombweightCode.InvalidUsage -> "用量不能为负"
            CombweightCode.InvalidFreq -> "频次不能为负"
            else -> "非法入参"
        }
    }

    private fun fail(code: CombweightCode, scheme: CombScheme, topK: Int, message: String): CombweightModel {
        // 失败条目榜单留空、占比归零，避免把未通过校验的排序结果流出。
        return CombweightModel(
            stage = CombweightStage.Failed,
            code = code,
            scheme = scheme,
            topK = topK,
            items = emptyList(),
            topItems = emptyList(),
            usageShare = 0.0,
            message = message
        )
    }
}
