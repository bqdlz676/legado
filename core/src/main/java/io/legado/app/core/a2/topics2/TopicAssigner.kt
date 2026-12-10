package io.legado.app.core.a2.topics2

/**
 * 待归属条目：条目标识、标题与信号分；信号分越界由归属层钳到 0..1 记账。
 *
 * 为什么标识与标题同一份入参：打分要读标题匹配，归组要按标识去重；拆成两次
 * 传参容易在打分与归组之间用错条目口径。
 *
 * @param itemId 条目唯一标识；空串仍参与打分，留待上层补标识
 * @param title 条目标题；用于专题名包含匹配
 * @param signalScore 信号分 0..1；非有限值或越界按钳值记账，不在此抛错
 */
data class TopicItem(
    val itemId: String,
    val title: String,
    val signalScore: Double,
)

/**
 * 一个专题桶：专题名、归属条目清单与桶内最高匹配分。
 *
 * 为什么桶内保留全部条目而不是只留分数：聚合要留审计痕迹，事后能回查某条目归到
 * 哪个专题；只留分数会丢掉成员清单，无法复核误归。
 *
 * @param label 专题名（原样保留，合并归一在辅助件处理）
 * @param members 归属本专题的条目清单
 * @param score 桶内最高匹配分 0..1
 */
data class TopicBucket(
    val label: String,
    val members: List<TopicItem>,
    val score: Double,
)

/**
 * 归属封闭三态：assumed（阈值合法、信号分未越界）/ clamped（阈值或信号分被夹取）/
 * invalid（空条目集；带回退空桶表）。
 *
 * 为什么三态穷尽：空输入必须显式落 Invalid 并给兜底表，禁止 null 兜底、禁止抛
 * 异常穿出去；上层 when 穷尽分支，漏分支编译期可见。
 */
sealed interface AssignOutcome {

    /** 归属完成：成桶清单与未归属条目互斥列出。 */
    data class Assumed(
        val buckets: List<TopicBucket>,
        val unassigned: List<TopicItem>,
    ) : AssignOutcome

    /** 阈值或信号分被夹取：归属结果仍给出，夹取事实与原因外露。 */
    data class Clamped(
        val buckets: List<TopicBucket>,
        val unassigned: List<TopicItem>,
        val reason: String,
    ) : AssignOutcome

    /** 非法输入：原因加回退桶表（空表），调用方走冷启动兜底路径。 */
    data class Invalid(
        val reason: String,
        val fallbackBuckets: List<TopicBucket>,
    ) : AssignOutcome
}

/**
 * 专题归属核心件：条目到专题的归属打分、阈值分桶；纯函数，时钟与 IO 全部外置。
 *
 * 为什么打分与分桶收口在一处：匹配分既要比阈值又要选最佳专题，两条规则共享同一
 * 份分数口径；散到外层会出现「分数够了但归错专题」的错位。
 */
object TopicAssigner {

    /** 标题包含专题名时的加分；信号分基础上加此值，封顶 1.0。 */
    const val TITLE_BONUS: Double = 0.5

    /**
     * 对一批条目出归属结论。
     *
     * 分支顺序：空条目集 → Invalid；阈值越界夹到 0..1；信号分非有限或越界夹取；
     * 逐条选最佳专题，达到阈值进桶，否则进未归属清单。
     */
    fun assign(
        items: List<TopicItem>,
        topicLabels: List<String>,
        threshold: Double,
    ): AssignOutcome {
        if (items.isEmpty()) {
            return AssignOutcome.Invalid(
                reason = "条目集合为空：共 0 条，不进入归属打分。",
                fallbackBuckets = emptyList(),
            )
        }

        val reasons = mutableListOf<String>()
        val effectiveThreshold = when {
            threshold.isNaN() || threshold < 0.0 -> {
                reasons += "阈值 $threshold 越界，夹到 0。"
                0.0
            }
            threshold > 1.0 -> {
                reasons += "阈值 $threshold 越界，夹到 1。"
                1.0
            }
            else -> threshold
        }

        val cleaned = items.map { item ->
            val safeScore = when {
                item.signalScore.isNaN() -> {
                    reasons += "条目 ${item.itemId} 信号分非有限，按 0 记账。"
                    0.0
                }
                item.signalScore < 0.0 -> {
                    reasons += "条目 ${item.itemId} 信号分 ${item.signalScore} 为负，按 0 记账。"
                    0.0
                }
                item.signalScore > 1.0 -> {
                    reasons += "条目 ${item.itemId} 信号分 ${item.signalScore} 超 1，按 1 记账。"
                    1.0
                }
                else -> item.signalScore
            }
            item.copy(signalScore = safeScore)
        }

        val buckets = mutableMapOf<String, MutableList<TopicItem>>()
        val unassigned = mutableListOf<TopicItem>()

        cleaned.forEach { item ->
            val best = bestMatch(item, topicLabels)
            if (best.label.isNotEmpty() && best.score >= effectiveThreshold) {
                buckets.getOrPut(best.label) { mutableListOf() }.add(item)
            } else {
                unassigned += item
            }
        }

        val bucketList = buckets.map { (label, members) ->
            val score = members.maxOf { matchScore(it, label) }
            TopicBucket(label, members.toList(), score)
        }.sortedBy { it.label }

        return if (reasons.isEmpty()) {
            AssignOutcome.Assumed(bucketList, unassigned)
        } else {
            AssignOutcome.Clamped(bucketList, unassigned, reasons.joinToString("；"))
        }
    }

    /** 单条目对单专题的匹配分：信号分加标题包含奖励，封顶 1.0。 */
    fun matchScore(item: TopicItem, label: String): Double {
        if (label.isBlank()) return item.signalScore.coerceIn(0.0, 1.0)
        val bonus = if (item.title.contains(label, ignoreCase = true)) TITLE_BONUS else 0.0
        return (item.signalScore + bonus).coerceIn(0.0, 1.0)
    }

    /** 选最佳专题：返回最佳专题名与分数；无专题可选时 label 为空串哨兵。 */
    private fun bestMatch(item: TopicItem, labels: List<String>): Best {
        var bestLabel = ""
        var bestScore = 0.0
        labels.forEach { label ->
            val score = matchScore(item, label)
            if (bestLabel.isEmpty() || score > bestScore) {
                bestLabel = label
                bestScore = score
            }
        }
        return Best(bestLabel, bestScore)
    }

    /** 最佳匹配中间态：专题名空串表示无候选，分数非空。 */
    private data class Best(val label: String, val score: Double)
}
