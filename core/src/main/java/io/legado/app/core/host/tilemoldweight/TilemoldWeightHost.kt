package io.legado.app.core.host.tilemoldweight

import kotlin.math.isFinite
import kotlin.math.ceil

/**
 * 窑位双权重排序执行层：归一化、加权、分解贡献段、输出 TopK。
 * 设计约束：非法候选剔除并按原因计数，不抛异常；排序稳定，并列时按 id 升序。
 */
class TilemoldWeightHost {

    /**
     * 排序入口。
     * @param slots 候选窑位；@param scheme 权重方案；@param k 取前几名，非正时返回空榜。
     * 为什么层数按数据集最大值归一：不同批次层数尺度不同，除以本批最大值可使两项都落在 0–1 再加权。
     */
    fun rank(slots: List<KilnSlot>, scheme: WeightScheme, k: Int): RankResult {
        val valid = mutableListOf<KilnSlot>()
        val reasonCount = mutableMapOf<ExcludeReason, Int>()

        // 分拣合法候选，并按固定顺序登记剔除原因；同一候选只记最先命中的原因。
        for (slot in slots) {
            val reason = excludeReason(slot)
            if (reason == null) {
                valid.add(slot)
            } else {
                reasonCount[reason] = reasonCount.getOrDefault(reason, 0) + 1
            }
        }
        val excluded = slots.size - valid.size

        // 空榜兜底：无合法候选时各列表为空，excluded 与原因表仍如实计数。
        if (valid.isEmpty()) {
            return RankResult(scheme.code, emptyList(), emptyList(), excluded, reasonCount)
        }

        // 层数归一基数：至少为 1，避免全零层数时除零。
        val maxTier = maxOf(1, valid.maxOf { it.tierCount })

        val scored = valid.map { slot ->
            val normTier = slot.tierCount.toDouble() / maxTier
            // 层数段：权重乘归一化层数；成品率段：权重乘成品率原值（本身已是 0–1）。
            val tierSegment = scheme.wTier * normTier
            val yieldSegment = scheme.wYield * slot.yieldRate
            val total = tierSegment + yieldSegment
            val tierShare = if (total > 0.0) tierSegment / total else 0.0
            SlotScore(
                id = slot.id,
                tierSegment = tierSegment,
                yieldSegment = yieldSegment,
                total = total,
                rank = 0,
                tierShare = tierShare,
                band = ""
            )
        }

        // 排序：总分降序；并列时 id 升序，保证同输入两次排序结果一致（幂等）。
        val ordered = scored.sortedWith(
            compareByDescending<SlotScore> { it.total }.thenBy { it.id }
        ).mapIndexed { index, score ->
            score.copy(rank = index + 1, band = bandOf(index + 1, scored.size))
        }

        // TopK：k 非正取空；超出合法件数时截到末尾，不补位、不报错。
        val topK = when {
            k <= 0 -> emptyList()
            else -> ordered.take(minOf(k, ordered.size))
        }

        return RankResult(
            scheme = scheme.code,
            topK = topK,
            all = ordered,
            excluded = excluded,
            excludedByReason = reasonCount
        )
    }

    /** 便捷重载：按方案 code 选择方案；查不到时兜底均衡方案，不抛异常。 */
    fun rank(slots: List<KilnSlot>, schemeCode: String, k: Int): RankResult {
        val scheme = WeightScheme.byCode(schemeCode) ?: WeightScheme.BALANCED
        return rank(slots, scheme, k)
    }

    /** 校验单件是否合法：供统计层与测试回查，口径与 rank 内分拣一致。 */
    fun isValid(slot: KilnSlot): Boolean {
        return excludeReason(slot) == null
    }

    /** 全部可用方案：供上层切换方案时枚举，不硬编码方案名。 */
    fun schemes(): List<WeightScheme> = WeightScheme.entries.toList()

    /**
     * 榜首与次席分差：返回第一名与第二名总分之差；仅一名时差为零。
     * 适用条件：判断榜首是否领先明显；分差过小需复核并列。
     */
    fun leadMargin(result: RankResult): Double {
        if (result.all.size < 2) return 0.0
        return result.all[0].total - result.all[1].total
    }

    /**
     * 该名次与下一名的分差；末名下差记零。
     * 适用条件：逐名注记排序松紧，口径与榜单顺序一致。
     */
    fun gapToNext(result: RankResult, rank: Int): Double {
        val index = rank - 1
        if (index < 0 || index >= result.all.size) return 0.0
        val current = result.all[index]
        val next = result.all.getOrNull(index + 1) ?: return 0.0
        return (current.total - next.total).coerceAtLeast(0.0)
    }

    /** 取榜单前 K 名 id；K 非正或超长度时按实际长度截断，不补位。 */
    fun topIds(result: RankResult, k: Int): List<String> {
        if (k <= 0) return emptyList()
        return result.all.take(k).map { it.id }
    }

    /**
     * 两件是否并列：总分差在浮点容差内视为并列。
     * 容差取 1e-9：两段加权后量纲为 0–1，此精度不改变真实高低。
     */
    fun isTie(a: SlotScore, b: SlotScore): Boolean {
        return kotlin.math.abs(a.total - b.total) <= 1e-9
    }

    /** 各档位条数统计：按 band 标签聚合，供批次结构注记。 */
    fun bandCounts(result: RankResult): Map<String, Int> {
        val counts = mutableMapOf<String, Int>()
        for (score in result.all) {
            counts[score.band] = counts.getOrDefault(score.band, 0) + 1
        }
        return counts
    }

    /**
     * 层数归一：层数除以本批最大值，基数兜底为 1 防除零。
     * 公开为方法便于统计层复用同一归一公式，不另写一份除法。
     */
    fun normalizeTier(tier: Int, maxTier: Int): Double {
        val base = maxOf(1, maxTier)
        return tier.toDouble() / base
    }

    /** 按中文方案名反查方案；查不到返回 null，由调用方兜底。 */
    fun schemeByLabel(label: String): WeightScheme? {
        return WeightScheme.entries.firstOrNull { it.label == label }
    }

    /** 合法上榜件数；供统计层回查榜单规模，不重复遍历 all。 */
    fun slotCount(result: RankResult): Int = result.all.size

    /** 剔除率：剔除件占原始候选之比；候选为空记零。 */
    fun excludedRate(total: Int, result: RankResult): Double {
        if (total <= 0) return 0.0
        return result.excluded.toDouble() / total
    }

    /**
     * 剔除原因判定：返回 null 表示合法；判定顺序固定，避免同一候选多原因重复计数。
     */
    private fun excludeReason(slot: KilnSlot): ExcludeReason? {
        if (slot.tierCount < 0) return ExcludeReason.NEG_TIER
        if (slot.id.isBlank()) return ExcludeReason.BLANK_ID
        if (!slot.yieldRate.isFinite()) return ExcludeReason.BAD_YIELD
        if (slot.yieldRate < 0.0 || slot.yieldRate > 1.0) return ExcludeReason.YIELD_RANGE
        return null
    }

    /**
     * 名次档位：榜首、中上、中段、靠后，按人数三档切分。
     * 边界写死：前 30% 为中上，30%–70% 为中段，其余靠后；人数不足一档时并入相邻档。
     */
    private fun bandOf(rank: Int, size: Int): String {
        if (rank == 1) return "榜首"
        val upperMid = ceil(size * 0.3).toInt()
        val upperMidRow = ceil(size * 0.7).toInt()
        return when {
            rank <= upperMid -> "中上"
            rank <= upperMidRow -> "中段"
            else -> "靠后"
        }
    }
}
