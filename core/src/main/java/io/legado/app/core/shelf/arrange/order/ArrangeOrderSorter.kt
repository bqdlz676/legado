package io.legado.app.core.shelf.arrange.order

import io.legado.app.core.text.order.LabelOrder

/**
 * 书架排序门面 · 四档纯规则（纯 JVM，零平台 / 协程 / IO / 日志 / 随机 / 系统钟依赖）。
 *
 * 比较口径：主键缺失沉底 → 主键比较 → 书名确定性兜底 → id 末位兜底。
 * 时间类降序（新的在前），文本 / 手动序升序；输入列表本身不被改写（纯函数）。
 */
object ArrangeOrderSorter {

    /** 文本空白连续段：半角空白与全角空格一并折叠，与分组归并的名称口径保持一致。 */
    private val WHITESPACE_RUN = Regex("[\\s\\u3000]+")

    /**
     * 按指定档位排序整架书籍。
     * @param books 输入快照序列；次序仅作稳定排序的原始依据，不被改写。
     * @param key 排序档位，见 [ArrangeOrderKey]。
     * @return 排序报告：带位次与缺失标记的序列 + 缺失计数。
     */
    fun sort(books: List<ArrangeOrderBook>, key: ArrangeOrderKey): ArrangeOrderReport {
        val ordered = books
            .sortedWith(Comparator { a, b -> compare(key, a, b) })
            .mapIndexed { index, book ->
                ArrangeOrderEntry(
                    book = book,
                    rank = index,
                    missingPrimary = isMissing(key, book),
                )
            }
        return ArrangeOrderReport(
            ordered = ordered,
            missingCount = ordered.count { it.missingPrimary },
        )
    }

    /** 总比较：缺失沉底闸 → 主键 → 书名兜底 → id 兜底；逐级返回，不等键穿透。 */
    private fun compare(key: ArrangeOrderKey, a: ArrangeOrderBook, b: ArrangeOrderBook): Int {
        val aMissing = isMissing(key, a)
        val bMissing = isMissing(key, b)
        // 缺失沉底闸：一方缺主键时缺者排后；双方都缺则落到并列兜底，不把缺失条目按脏值参与主键比较。
        if (aMissing != bMissing) return if (aMissing) 1 else -1

        val primary = primaryCompare(key, a, b)
        if (primary != 0) return primary

        // 同值兜底：先按书名确定性字典序；书名仍并列再按 id，消除同键并列抖动。
        val title = compareLabel(a.title, b.title)
        if (title != 0) return title
        return a.id.compareTo(b.id)
    }

    /** 主键缺失判定：各档缺失口径不同，集中此处便于单测反例回源。 */
    private fun isMissing(key: ArrangeOrderKey, book: ArrangeOrderBook): Boolean = when (key) {
        ArrangeOrderKey.RECENT_READ -> book.lastReadAt <= ArrangeOrderConstants.MISSING_TIME
        ArrangeOrderKey.TITLE -> book.title.isBlank()
        ArrangeOrderKey.AUTHOR -> book.author.isBlank()
        ArrangeOrderKey.MANUAL -> book.manualOrder == ArrangeOrderConstants.MISSING_MANUAL
    }

    /** 主键比较：时间降序，文本 / 手动序升序；缺失条目已在沉底闸拦截，此处只比有效值。 */
    private fun primaryCompare(key: ArrangeOrderKey, a: ArrangeOrderBook, b: ArrangeOrderBook): Int = when (key) {
        ArrangeOrderKey.RECENT_READ -> b.lastReadAt.compareTo(a.lastReadAt)
        ArrangeOrderKey.TITLE -> compareLabel(a.title, b.title)
        ArrangeOrderKey.AUTHOR -> compareText(a.author, b.author)
        ArrangeOrderKey.MANUAL -> a.manualOrder.compareTo(b.manualOrder)
    }

    /** 文本比较：先折叠空白再按 UTF-16 代码单元字典序；不引 Collator，避免 Locale 导致单测漂移。 */
    private fun compareText(x: String, y: String): Int =
        normalizeText(x).compareTo(normalizeText(y))

    /** 书名 / 占位标签比较：天干序数优先，其余字符回落码元序；口径见 [LabelOrder]。 */
    private fun compareLabel(x: String, y: String): Int =
        LabelOrder.compare(normalizeText(x), normalizeText(y))

    private fun normalizeText(raw: String): String =
        raw.trim().replace(WHITESPACE_RUN, " ")
}
