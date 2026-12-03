package io.legado.app.core.quote

import io.legado.app.core.quote.MarkerRejectReason.BLANK_SOURCE_KEY
import io.legado.app.core.quote.MarkerRejectReason.DUPLICATE_ORDER
import io.legado.app.core.quote.MarkerRejectReason.EMPTY_COLLECTION
import io.legado.app.core.quote.MarkerRejectReason.EXCERPT_OVER_LIMIT
import io.legado.app.core.quote.MarkerRejectReason.KEY_TOO_LONG
import io.legado.app.core.quote.MarkerRejectReason.NON_POSITIVE_LIMIT

/**
 * 引文角标编号分配纯函数内核：按出现序归一后升序编号，同一来源键复用首编号并累计复用
 * 次数；不同来源达到编号上限后落耗满态并计未编号条数；空集 / 上限非正 / 超硬上限 / 空白
 * 键 / 超长键 / 出现序重复各走封闭 sealed 分支。
 *
 * 为什么存在：分享卡与批注正文里同一出处会被多处再次引用，角标必须复用首号才能回指同一
 * 来源；编号若随输入哈希序或遍历序漂移，两次导出的上标会指向不同条目。本件把「归一 /
 * 递增 / 复用 / 耗满计数 / 封闭拒绝」规则封进纯 JVM 函数，不读平台类型、不起线程、不写
 * 文件系统，调用方只消费 [MarkerState] 快照。
 *
 * 〔校验顺序〕固定：空集 → 上限非正 → 条目超硬上限 → 来源键空白 → 键超长 → 出现序重复；
 * 首个失败即返回，保证同输入两次分配走同一分支、结果确定。
 *
 * 〔编号口径〕
 * - 出现序归一：输入列表顺序任意，先按 [QuoteMarkerQuote.order] 升序稳定排序再分配；
 *   序号重复已在校验阶段拒绝，排序不存在并列歧义。
 * - 新来源编号从 1 起递增，禁跳号；同来源命中既有键复用首号，复用次数累加。
 * - 达到 [limit] 个在册不同来源后，后续新来源未编号并计入未编号条数；已在册来源的再次
 *   出现仍复用既有编号，不进未编号计数。
 * - 输出清单按编号升序；同输入两次调用逐字段一致，不依赖哈希遍历序。
 */
object QuoteMarkerAssigner {

    /**
     * 分配一批引文出现记录的角标编号。
     *
     * @param quotes 引文出现记录；顺序任意，内部按出现序归一；空集落
     *   [MarkerRejectReason.EMPTY_COLLECTION]
     * @param limit 本批编号上限；≤ 0 落 [MarkerRejectReason.NON_POSITIVE_LIMIT]
     * @return 封闭状态：已编号 / 已耗满 / 拒绝
     */
    fun assign(quotes: List<QuoteMarkerQuote>, limit: Int = MAX_MARKER_NUMBER): MarkerState {
        if (quotes.isEmpty()) {
            return MarkerState.Rejected(
                reasonCode = EMPTY_COLLECTION,
                reason = "引文集为空；须上层先摘出至少一条引文出现记录再分配编号",
                rejectedKey = "",
                rejectedOrder = null,
            )
        }
        if (limit <= 0) {
            return MarkerState.Rejected(
                reasonCode = NON_POSITIVE_LIMIT,
                reason = "编号上限 $limit 非正；须传入 ≥ 1 的上界",
                rejectedKey = "",
                rejectedOrder = null,
            )
        }
        if (quotes.size > MAX_MARKER_NUMBER) {
            return MarkerState.Rejected(
                reasonCode = EXCERPT_OVER_LIMIT,
                reason = "引文数 ${quotes.size} 超过硬上限 $MAX_MARKER_NUMBER；" +
                    "整批拒绝，不在内核静默截断",
                rejectedKey = "",
                rejectedOrder = null,
            )
        }

        for (quote in quotes) {
            val key = normalizeKey(quote.sourceKey)
            if (key.isEmpty()) {
                return MarkerState.Rejected(
                    reasonCode = BLANK_SOURCE_KEY,
                    reason = "来源键为空或纯空白；须上层补有效引文出处后再分配",
                    rejectedKey = quote.sourceKey,
                    rejectedOrder = quote.order,
                )
            }
            if (key.length > MAX_MARKER_SOURCE_KEY_LENGTH) {
                return MarkerState.Rejected(
                    reasonCode = KEY_TOO_LONG,
                    reason = "来源键 ${key.length} 码元超过上限 $MAX_MARKER_SOURCE_KEY_LENGTH；" +
                        "整条拒绝，不做前缀截断",
                    rejectedKey = quote.sourceKey,
                    rejectedOrder = quote.order,
                )
            }
        }

        val seenOrders = HashSet<Int>()
        for (quote in quotes) {
            if (!seenOrders.add(quote.order)) {
                return MarkerState.Rejected(
                    reasonCode = DUPLICATE_ORDER,
                    reason = "出现序 ${quote.order} 重复；先后次序无法唯一确定，须上层校正序号",
                    rejectedKey = quote.sourceKey,
                    rejectedOrder = quote.order,
                )
            }
        }

        val ordered = quotes.sortedBy { it.order }
        val registry = LinkedHashMap<String, MarkerNumberRecord>()
        var nextNumber = FIRST_NUMBER
        var unnumberedCount = 0

        for (quote in ordered) {
            val key = normalizeKey(quote.sourceKey)
            val existing = registry[key]
            if (existing != null) {
                registry[key] = existing.copy(reuseCount = existing.reuseCount + 1)
                continue
            }
            if (registry.size < limit) {
                registry[key] = MarkerNumberRecord(
                    number = nextNumber,
                    sourceKey = key,
                    reuseCount = 1,
                )
                nextNumber += 1
            } else {
                unnumberedCount += 1
            }
        }

        val records = registry.values.sortedBy { it.number }
        return if (unnumberedCount > 0) {
            MarkerState.Exhausted(
                records = records,
                unnumberedCount = unnumberedCount,
                limit = limit,
            )
        } else {
            val totalReuseCount = records.sumOf { it.reuseCount - 1 }
            MarkerState.Numbered(
                records = records,
                totalReuseCount = totalReuseCount,
            )
        }
    }

    /** 按 [MarkerEvent.Submit] 推进；事件口径与 [assign] 一致。 */
    fun submitEvent(event: MarkerEvent.Submit): MarkerState =
        assign(event.quotes, event.limit)

    /** 来源键归一：去首尾空白；大小写 / 全半角折叠归文本规范化层，本件不做。 */
    private fun normalizeKey(raw: String): String = raw.trim()

    companion object {

        /** 首个分配编号；编号从 1 起，不使用 0。 */
        private const val FIRST_NUMBER: Int = 1
    }
}
