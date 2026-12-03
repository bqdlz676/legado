package io.legado.app.core.index

import io.legado.app.core.index.IndexHotRankState.DEFAULT_MIN_HOT_SCORE
import io.legado.app.core.index.IndexHotRankState.DEFAULT_TOP_N
import io.legado.app.core.index.IndexHotRankState.EntryStat
import io.legado.app.core.index.IndexHotRankState.HotRankEvent
import io.legado.app.core.index.IndexHotRankState.HotRankResult
import io.legado.app.core.index.IndexHotRankState.MAX_ENTRIES
import io.legado.app.core.index.IndexHotRankState.RankedEntry
import io.legado.app.core.index.IndexHotRankState.RejectReason
import io.legado.app.core.index.IndexHotRankState.RECENCY_WINDOW_MILLIS

/**
 * 索引条目热度排序与冷启动剔除纯函数内核（纯 JVM，零平台依赖，可纯 JVM 单测）。
 *
 * 为什么归 core：给定一批 [EntryStat] 与参考时刻，配置闸、条目闸、热度计分、时效衰减、
 * 冷启动剔除、热度降序与同分稳定并列都是封闭规则判定；本件不做分词、不读时钟（参考时刻由
 * 接线层注入）、不读写存储、不起线程，不 import `android.*` / `androidx.*` /
 * `io.legado.app.ui.*`（纯度闸 `data_scripts/check-core-purity.py` 机械判红）。
 * 访问统计采集、榜单持久化与页面渲染归后置接线层。
 *
 * 〔闸门顺序，固定不变〕
 * 1. 阈值闸：[threshold] ≤ 0 → [HotRankResult.Rejected]（[RejectReason.NON_POSITIVE_THRESHOLD]）。
 * 2. topN 闸：[topN] ≤ 0 → [RejectReason.INVALID_TOP_N]，不静默钳到默认条数。
 * 3. 参考时刻闸：[nowMillis] < 0 → [RejectReason.INVALID_REFERENCE_TIME]。
 * 4. 批次上限闸：条目数超 [MAX_ENTRIES] → [RejectReason.ENTRY_OVER_LIMIT]，不静默截断。
 * 5. 逐条闸：键空白 → [RejectReason.EMPTY_KEY]；浏览次数为负 →
 *    [RejectReason.NEGATIVE_VISIT_COUNT]；访问时刻为负 → [RejectReason.ILLEGAL_TIMESTAMP]。
 * 6. 计分：热度分 = 浏览次数 × 时效权重 / 100（整数化）；低于阈值进冷启动剔除集并回报条数。
 * 7. 排序：留榜条目按热度分降序，同分按条目键字典序升序稳定并列；不依赖 hash 序。
 * 8. 截断：排序后取前 [topN] 条；超出 topN 的截断条数与冷启动剔除数分开记账。
 *
 * 〔纯函数约束〕不就地改动入参表与入参条目；同输入两次调用结论逐字段一致（幂等）；
 * 不抛运行时异常，非法输入一律落封闭 [HotRankResult] 分支。
 *
 * 〔时效口径，W22 重复风险登记〕本件时效权重只服务于「同一批次内新旧条目谁更靠前」的比较，
 * 分段线性衰减（窗口内 100→50，第二个窗口内 50→0）；与 `core/tagcloud/TagCloudLayout`
 * 的对数复合分（书数 + 热度折减相加）口径不同，也与 `core/sort/ShelfSortPlanner` 的
 * 最近阅读键排序分域；三处未来在索引页汇合时须由接线层核对活跃口径是否对齐。
 */
object IndexHotRanker {

    /** 时效权重满值：窗口内最新访问的条目权重 100。 */
    private const val WEIGHT_FULL: Int = 100

    /** 窗口末端权重：满一个时效窗口后权重降到 50。 */
    private const val WEIGHT_EDGE: Int = 50

    /**
     * 便捷入口：按条目统计清单直接排序，使用默认阈值与默认 topN。
     *
     * 纯函数：不读时钟、不抛异常、不改入参；产出快照不可变，由接线层决定如何落榜。
     */
    fun rank(entries: List<EntryStat>, nowMillis: Long): HotRankResult =
        rank(entries, nowMillis, DEFAULT_MIN_HOT_SCORE, DEFAULT_TOP_N)

    /**
     * 排序一批条目：经配置闸、批次闸、逐条闸后计分、剔除、降序并列前 N，返回封闭三态之一。
     *
     * 纯函数：不读时钟、不抛异常、不就地改条目与入参表；同输入两次调用逐字段一致。
     *
     * @param entries 条目统计清单；条目键、浏览次数、最近访问时刻见 [EntryStat]。
     * @param nowMillis 参考时刻（毫秒时间戳）；纯函数不读系统时钟，由接线层注入。
     * @param threshold 热度分阈值；低于阈值进冷启动剔除集，必须为正整数。
     * @param topN 取前 N 条数；必须为正整数。
     */
    fun rank(
        entries: List<EntryStat>,
        nowMillis: Long,
        threshold: Int,
        topN: Int,
    ): HotRankResult {
        val events = mutableListOf<HotRankEvent>()

        // 闸一：热度阈值非正。
        if (threshold <= 0) {
            events += HotRankEvent.ThresholdInvalid(threshold)
            return reject(
                reason = RejectReason.NON_POSITIVE_THRESHOLD,
                message = "热度阈值 $threshold 非正（须为正整数），整条拒绝",
                offendingKey = "",
                events = events,
            )
        }

        // 闸二：取前 N 条数非正。
        if (topN <= 0) {
            events += HotRankEvent.TopNInvalid(topN)
            return reject(
                reason = RejectReason.INVALID_TOP_N,
                message = "取前 N 条数 $topN 非正（须为正整数），整条拒绝",
                offendingKey = "",
                events = events,
            )
        }

        // 闸三：参考时刻非法。
        if (nowMillis < 0) {
            events += HotRankEvent.ReferenceTimeIllegal(nowMillis)
            return reject(
                reason = RejectReason.INVALID_REFERENCE_TIME,
                message = "参考时刻 $nowMillis 为负（非法时间戳），整条拒绝",
                offendingKey = "",
                events = events,
            )
        }

        // 闸四：批次条目数超上限；整条拒绝，不静默截断尾部条目。
        if (entries.size > MAX_ENTRIES) {
            events += HotRankEvent.OverLimit(entries.size, MAX_ENTRIES)
            return reject(
                reason = RejectReason.ENTRY_OVER_LIMIT,
                message = "条目 ${entries.size} 条超上限 $MAX_ENTRIES 条，整条拒绝",
                offendingKey = "",
                events = events,
            )
        }

        // 闸五 + 计分：逐条过键闸、计数闸、时刻闸，再算热度分与剔除集。
        val kept = mutableListOf<RankedEntry>()
        var removedCount = 0
        for (entry in entries) {
            val key = entry.entryKey.trim()
            if (key.isEmpty()) {
                events += HotRankEvent.KeyBlank(entry.entryKey)
                return reject(
                    reason = RejectReason.EMPTY_KEY,
                    message = "条目键归一后为空（空串 / 纯空白），无法排序",
                    offendingKey = entry.entryKey,
                    events = events,
                )
            }
            if (entry.visitCount < 0) {
                events += HotRankEvent.VisitCountNegative(key, entry.visitCount)
                return reject(
                    reason = RejectReason.NEGATIVE_VISIT_COUNT,
                    message = "条目「$key」浏览次数 ${entry.visitCount} 为负，整条拒绝",
                    offendingKey = key,
                    events = events,
                )
            }
            if (entry.lastVisitAtMillis < 0) {
                events += HotRankEvent.TimestampIllegal(key, entry.lastVisitAtMillis)
                return reject(
                    reason = RejectReason.ILLEGAL_TIMESTAMP,
                    message = "条目「$key」访问时刻 ${entry.lastVisitAtMillis} 为负（非法时间戳），整条拒绝",
                    offendingKey = key,
                    events = events,
                )
            }

            val age = nowMillis - entry.lastVisitAtMillis
            val weight = recencyWeight(age)
            val score = (entry.visitCount * weight / WEIGHT_FULL).toInt()
            if (score < threshold) {
                removedCount += 1
                events += HotRankEvent.EntryCold(key, score, threshold)
            } else {
                val ranked = RankedEntry(
                    entryKey = key,
                    score = score,
                    visitCount = entry.visitCount,
                    lastVisitAtMillis = entry.lastVisitAtMillis,
                )
                kept += ranked
                events += HotRankEvent.EntryScored(key, score, entry.visitCount, weight)
            }
        }

        // 全部剔除（含空批次）：冷启动剔除集即整批，剔除数显式回报，禁静默降级成空榜单。
        if (kept.isEmpty()) {
            events += HotRankEvent.RankedBatch(0, removedCount, topN)
            return HotRankResult.AllCold(removedCount = removedCount, events = events.toList())
        }

        // 排序：热度分降序，同分按条目键字典序升序稳定并列；比较器不引入 hash 序与输入序兜底。
        val sorted = kept.sortedWith(
            compareByDescending<RankedEntry> { it.score }.thenBy { it.entryKey },
        )
        val top = sorted.take(topN)
        val truncatedCount = sorted.size - top.size
        events += HotRankEvent.RankedBatch(sorted.size, removedCount, topN)
        return HotRankResult.Ranked(
            top = top,
            removedCount = removedCount,
            truncatedCount = truncatedCount,
            events = events.toList(),
        )
    }

    /**
     * 时效权重：距参考时刻的年龄（毫秒）分段线性折算成 0–100 整数权重。
     *
     * 口径：年龄 ≤0（新于参考时刻，按最新处理）权重 100；满一个 [RECENCY_WINDOW_MILLIS]
     * 窗口降到 50；满第二个窗口降到 0。确定性：纯整数算术，同年龄两次折算逐值一致。
     */
    private fun recencyWeight(ageMillis: Long): Int {
        return when {
            ageMillis <= 0 -> WEIGHT_FULL
            ageMillis <= RECENCY_WINDOW_MILLIS -> {
                val drop = (ageMillis * (WEIGHT_FULL - WEIGHT_EDGE) / RECENCY_WINDOW_MILLIS).toInt()
                WEIGHT_FULL - drop
            }

            else -> {
                val over = ageMillis - RECENCY_WINDOW_MILLIS
                val drop = (over * WEIGHT_EDGE / RECENCY_WINDOW_MILLIS).toInt()
                (WEIGHT_EDGE - drop).coerceAtLeast(0)
            }
        }
    }

    /** 收口一条拒绝态：事件列表先固化为不可变快照，避免调用方再改留痕。 */
    private fun reject(
        reason: RejectReason,
        message: String,
        offendingKey: String,
        events: MutableList<HotRankEvent>,
    ): HotRankResult.Rejected =
        HotRankResult.Rejected(
            reason = reason,
            message = message,
            offendingKey = offendingKey,
            events = events.toList(),
        )
}
