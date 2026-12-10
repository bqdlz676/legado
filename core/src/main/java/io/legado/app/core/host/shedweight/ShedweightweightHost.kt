package io.legado.app.core.host.shedweight

import io.legado.app.core.text.order.LabelOrder

/**
 * 双权重排序入口。
 * 为什么排序与归一化都收在 Host：两段贡献的口径只此一处，Stats 只做汇总；
 * 适用条件：条目列表可为空，TopK 越界自动夹取，全程不抛异常、不返回 null。
 * 排序思路：密实度越高越好，耗草量越低越好；耗草先按本批最大值归一，再取反向计入综合分。
 */
class ShedweightHost {

    // 密实度满分：与 densityScore 的 0–100 口径对齐，归一化除以此值
    private val densityFullMark = 100.0

    /**
     * 主排序入口。
     * @param items 待评蓑衣条目；@param scheme 权重方案；@param topK 截取条数。
     * 为什么空表也返 RankResult：上层批量流程按结果对象取条目，返空列表比返 null 安全。
     */
    fun rank(items: List<WeightItem>, scheme: WeightScheme, topK: Int): RankResult {
        // 清洗条目：非法数值夹到 0，空名补占位，保证后续归一化与排序不被脏值带偏
        val sanitized = items.map { sanitize(it) }
        if (sanitized.isEmpty()) {
            return RankResult(scheme = scheme, entries = emptyList(), totalItems = 0, requestedTopK = topK, truncated = false)
        }

        // 耗草与密实同口径 0–100：归一化除以满分 100，不按本批最大值相对归一。
        val scored = sanitized.map { item -> score(item, scheme) }

        // 排序：综合分降序；同分按名称升序兜底（天干序），保证并列时结果稳定可复现
        val ordered = scored.sortedWith(
            Comparator { x, y ->
                val scoreCmp = y.totalScore.compareTo(x.totalScore)
                if (scoreCmp != 0) return@Comparator scoreCmp
                LabelOrder.compare(x.name, y.name)
            }
        )

        // TopK 夹取：K 小于 1 按 1 处理，K 大于条目数按全量处理；截断标志单独记录
        val k = when {
            topK < 1 -> 1
            topK > ordered.size -> ordered.size
            else -> topK
        }
        val truncated = ordered.size > k
        val top = ordered.take(k).mapIndexed { index, entry -> entry.copy(rank = index + 1) }

        return RankResult(
            scheme = scheme,
            entries = top,
            totalItems = ordered.size,
            requestedTopK = topK,
            truncated = truncated
        )
    }

    // 单条打分：两段贡献分开算，再合成综合分；占比在综合分为正的前提下才相除
    private fun score(item: WeightItem, scheme: WeightScheme): RankedEntry {
        // 密实归一化：0–100 夹到 0–1，负分与超满分都不进排序
        val densityNorm = (item.densityScore.coerceIn(0.0, densityFullMark) / densityFullMark)
        // 耗草归一化：与密实同 0–100 口径，除以满分 100，夹到 0–1
        val costNorm = (item.grassCost.coerceAtLeast(0.0) / densityFullMark).coerceIn(0.0, 1.0)
        // 密实段贡献：权重乘密实归一；耗草段贡献：权重乘（1 − 耗草归一），耗草越少得分越高
        val densityContrib = scheme.densityWeight * densityNorm
        val costContrib = scheme.costWeight * (1.0 - costNorm)
        val total = densityContrib + costContrib
        // 占比分解：综合分为正才按两段贡献相除；总分为 0 或负时两段占比都记 0，不硬凑成 1
        val densityShare: Double
        val costShare: Double
        if (total > 0.0) {
            densityShare = densityContrib / total
            costShare = costContrib / total
        } else {
            densityShare = 0.0
            costShare = 0.0
        }
        return RankedEntry(
            name = item.name,
            rank = 0,
            totalScore = total,
            densityContrib = densityContrib,
            costContrib = costContrib,
            densityShare = densityShare,
            costShare = costShare,
            densityNorm = densityNorm,
            costNorm = costNorm
        )
    }

    // 条目清洗：NaN 与负密实度夹到 0，耗草负值夹到 0，空名补占位串；
    // 清洗只在打分前做，不回写调用方传入的原对象
    private fun sanitize(item: WeightItem): WeightItem {
        val density = if (item.densityScore.isFinite()) {
            item.densityScore.coerceIn(0.0, densityFullMark)
        } else {
            0.0
        }
        val cost = if (item.grassCost.isFinite()) {
            item.grassCost.coerceAtLeast(0.0)
        } else {
            0.0
        }
        val name = item.name.ifBlank { "未命名蓑衣" }
        return WeightItem(name = name, densityScore = density, grassCost = cost)
    }

    // 两套方案权重只读出口：Stats 做方案对照时取用，避免另写一份权重表
    fun schemes(): List<WeightScheme> = listOf(WeightScheme.BALANCED, WeightScheme.GRASS_SAVING)

    /**
     * 单条目复核入口。
     * 为什么单独留这道门：测试与工艺注记常常只看一件蓑衣的两段贡献，
     * 不必跑整批排序；单件耗草归一化基准取自身，costNorm 记 1，仅用于复核密实段。
     */
    fun inspect(item: WeightItem, scheme: WeightScheme): RankedEntry {
        val sanitized = sanitize(item)
        return score(sanitized, scheme)
    }

    // 权重自洽校验：两段权重之和必须为 1，方案切换时防止权重漂移成二选一之外的混搭
    fun weightsBalanced(scheme: WeightScheme): Boolean {
        return Math.abs(scheme.densityWeight + scheme.costWeight - 1.0) < 1e-9
    }

    // 方案标签清单：报表遍历方案时引用，标签不另写一份
    fun schemeLabels(): List<String> = schemes().map { it.label }

    // 默认截取条数：条目过多时榜首梯队先取十条，兼顾排序速度与选型视野
    fun defaultTopK(): Int = 10

    // 条目名清单：按排名顺序导出，注记流水展示用
    fun rankedNames(result: RankResult): List<String> = result.entries.map { it.name }

    // 名次回查：按条目名找名次，未上榜返 -1；供注记回答"某件蓑衣排第几"
    fun rankOf(result: RankResult, name: String): Int {
        val hit = result.entries.firstOrNull { it.name == name }
        return hit?.rank ?: -1
    }
}
