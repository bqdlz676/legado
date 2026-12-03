package io.legado.app.core.quote

import io.legado.app.core.quote.DedupRejectReason.BLANK_BOOK_ID
import io.legado.app.core.quote.DedupRejectReason.BLANK_TEXT
import io.legado.app.core.quote.DedupRejectReason.NEGATIVE_CHAPTER_INDEX
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [QuoteDeduplicator] 重复摘录去重与合并回归 pin 契约测试（决策表钉既有行为；纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 〔定位〕本件不新增口径、不引入新语义，只把 [QuoteDeduplicator] / [QuoteDedupState] 既有公开入口的
 * 分支行为逐条钉死：每条断言注释标注被 pin 的源码文件与行号；最短可比长度沿用
 * [MIN_COMPARABLE_LENGTH] 当前取值，源码常量无注释处写「沿用既有实现，不新增口径」。
 *
 * 〔覆盖〕正常路径（完全相同去重、包含合并累计来源）、边界值（时间戳并列兜底、阈值等值参与）、
 * 拒绝分支（空白文本 / 空白书 id / 负章下标）、校验顺序前置闸、跨书不合并、稳定排序键序、
 * 条数守恒、事件同口径、同输入幂等。
 */
class QuoteDedupPinContractTest {

    /** 夹具快捷构造一条摘录；时间戳默认 1。 */
    private fun rec(
        id: String,
        bookId: String = "B1",
        chapterIndex: Int = 0,
        text: String,
        timestamp: Long = 1L,
    ) = QuoteExcerptRecord(id, bookId, chapterIndex, text, timestamp)

    /** 夹具快捷去重。 */
    private fun dedup(vararg records: QuoteExcerptRecord): DedupState =
        QuoteDeduplicator.deduplicate(records.toList())

    // ---- 拒绝分支：校验顺序固定（QuoteDeduplicator.kt:16-17 首个失败即返回） ----

    /** 归一后空白：落 Rejected(BLANK_TEXT)，不进入分组。 */
    @Test
    fun pin_blankText_rejected() {
        // QuoteDeduplicator.kt:38-44 normalized.isEmpty() → Rejected(BLANK_TEXT, rejectedId)
        val state = dedup(rec("r1", text = "   \t\n")) as DedupState.Rejected
        assertEquals(BLANK_TEXT, state.reasonCode)
        assertEquals("r1", state.rejectedId)
        assertTrue(state.reason.isNotBlank())
    }

    /** 校验顺序：空白文本先于空白书 id 拦下——两者同缺时落 BLANK_TEXT。 */
    @Test
    fun pin_validationOrder_textBeforeBookId() {
        // QuoteDeduplicator.kt:38 文本空白闸在 :45 书 id 闸之前；首个失败即返回
        val state = dedup(rec("r1", bookId = "  ", text = "　 \n")) as DedupState.Rejected
        assertEquals(BLANK_TEXT, state.reasonCode)
    }

    /** 校验顺序：空白书 id 先于负章下标拦下——身份缺失误按负下标吞掉。 */
    @Test
    fun pin_validationOrder_bookIdBeforeChapterIndex() {
        // QuoteDeduplicator.kt:45 书 id 闸在 :52 章下标闸之前；首个失败即返回
        val state = dedup(rec("r1", bookId = "", chapterIndex = -1, text = "有效摘录文本")) as DedupState.Rejected
        assertEquals(BLANK_BOOK_ID, state.reasonCode)
    }

    /** 负章下标：落 Rejected(NEGATIVE_CHAPTER_INDEX)，不按 0 兜底。 */
    @Test
    fun pin_negativeChapterIndex_rejected() {
        // QuoteDeduplicator.kt:52-58 chapterIndex < 0 → Rejected(NEGATIVE_CHAPTER_INDEX, rejectedId)
        val state = dedup(rec("r1", chapterIndex = -1, text = "颍考叔纯孝")) as DedupState.Rejected
        assertEquals(NEGATIVE_CHAPTER_INDEX, state.reasonCode)
        assertEquals("r1", state.rejectedId)
    }

    // ---- 完全相同去重 ----

    /** 同组归一文本逐字相等判重：保留最新时间戳条目，来源次数与来源 id 留痕。 */
    @Test
    fun pin_exactDup_keepsLatestTimestamp() {
        // QuoteDeduplicator.kt:107-109 maxWith 时间戳降序；:110-114 sourceCount / sourceIds 留痕
        val old = rec("r1", text = "颍考叔纯孝", timestamp = 100)
        val new = rec("r2", text = "颍考叔纯孝", timestamp = 200)
        val state = dedup(old, new) as DedupState.Deduplicated
        val kept = state.retained.single()
        assertEquals(200, kept.record.timestamp)
        assertEquals("r2", kept.record.id)
        assertEquals(2, kept.sourceCount)
        assertEquals(listOf("r1", "r2"), kept.sourceIds)
    }

    /** 时间戳并列：按 id 字典序小者保留，不依赖哈希遍历序。 */
    @Test
    fun pin_tieTimestamp_idAscendingKept() {
        // QuoteDeduplicator.kt:108 thenBy { it.id } 并列兜底键
        val b = rec("r-b", text = "颍考叔纯孝", timestamp = 100)
        val a = rec("r-a", text = "颍考叔纯孝", timestamp = 100)
        val state = dedup(b, a) as DedupState.Deduplicated
        assertEquals("r-a", state.retained.single().record.id)
    }

    // ---- 包含关系合并 ----

    /** 短串被长串包含：保留长串，来源次数与来源 id 累计并入，不丢任何来源。 */
    @Test
    fun pin_containmentMerged_longerKeptSourcesAccumulated() {
        // QuoteDeduplicator.kt:146-153 并入 registry[container]，sourceCount / sourceIds 累计
        val short = rec("r1", text = "纯孝", timestamp = 1)
        val long = rec("r2", text = "颍考叔纯孝", timestamp = 2)
        val state = dedup(short, long) as DedupState.Deduplicated
        val kept = state.retained.single()
        assertEquals("颍考叔纯孝", kept.record.text)
        assertEquals(2, kept.sourceCount)
        assertTrue(kept.sourceIds.containsAll(listOf("r1", "r2")))
        assertEquals(1, state.removedCount)
    }

    /** 短于最短可比长度：不做包含判定，单字噪声不并入长串。 */
    @Test
    fun pin_belowMinimumLength_noContainment() {
        // QuoteDeduplicator.kt:134 shortKey.length < MIN_COMPARABLE_LENGTH → 跳过包含判定
        val short = rec("r1", text = "孝")
        val long = rec("r2", text = "颍考叔纯孝")
        val state = dedup(short, long) as DedupState.NoDuplicates
        assertEquals(2, state.retained.size)
    }

    // ---- 分组边界：跨书 / 跨章不合并 ----

    /** 跨书同文：分组键含 bookId，归一文本完全相同也不去重。 */
    @Test
    fun pin_crossBookExactMatch_notDeduped() {
        // QuoteDeduplicator.kt:65-68 分组键 = (bookId, chapterIndex)；跨书各成一组
        val a = rec("r1", bookId = "B1", text = "同文摘录")
        val b = rec("r2", bookId = "B2", text = "同文摘录")
        val state = dedup(a, b) as DedupState.NoDuplicates
        assertEquals(2, state.retained.size)
    }

    // ---- 稳定排序与守恒 ----

    /** 输出按章下标 → 归一文本 → 书 id → id 升序稳定排列，并列全部落确定兜底键。 */
    @Test
    fun pin_stableSort_chapterTextBookIdId() {
        // QuoteDeduplicator.kt:181-186 STABLE_COMPARATOR 四级升序键
        val byBookB2 = rec("r1", bookId = "B2", chapterIndex = 0, text = "同文")
        val byBookB1 = rec("r2", bookId = "B1", chapterIndex = 0, text = "同文")
        val nextChapter = rec("r3", bookId = "B1", chapterIndex = 1, text = "别章")
        val state = dedup(byBookB2, byBookB1, nextChapter) as DedupState.NoDuplicates
        assertEquals(listOf("r2", "r1", "r3"), state.retained.map { it.record.id })
    }

    /** 守恒：保留条数 + 移除条数 == 合法输入条数；合并只累计来源，不丢条目。 */
    @Test
    fun pin_conservation_retainedPlusRemovedEqualsInput() {
        // QuoteDeduplicator.kt:76 removedCount += group.size - afterContainment.size；:81-89 两态分流
        val input = listOf(
            rec("r1", text = "重复摘录甲", timestamp = 1),
            rec("r2", text = "重复摘录甲", timestamp = 2),
            rec("r3", text = "重复摘录乙", timestamp = 1),
            rec("r4", text = "重复摘录乙", timestamp = 2),
            rec("r5", text = "丙"),
            rec("r6", text = "丁"),
        )
        val state = QuoteDeduplicator.deduplicate(input) as DedupState.Deduplicated
        assertEquals(input.size, state.retainedCount + state.removedCount)
        assertEquals(4, state.retainedCount)
        assertEquals(2, state.removedCount)
    }

    // ---- 事件口径与幂等 ----

    /** Submit 事件入口与 deduplicate 直入口同口径，两次结论逐字段相等。 */
    @Test
    fun pin_submitEvent_sameAsDirectEntry() {
        // QuoteDeduplicator.kt:95 submit(event) = deduplicate(event.excerpts)
        val input = listOf(
            rec("r1", text = "颍考叔纯孝", timestamp = 1),
            rec("r2", text = "纯孝", timestamp = 2),
        )
        assertEquals(QuoteDeduplicator.deduplicate(input), QuoteDeduplicator.submit(DedupEvent.Submit(input)))
    }

    /** 同输入两次调用逐字段一致；去重不依赖可变状态或遍历哈希序。 */
    @Test
    fun pin_idempotent_sameResult() {
        // QuoteDeduplicator.kt:24-25 纯函数、同输入两次调用逐字段一致（幂等）
        val input = listOf(
            rec("r1", text = "颍考叔纯孝", timestamp = 1),
            rec("r2", text = "纯孝", timestamp = 2),
            rec("r3", text = "独立条目", timestamp = 3),
        )
        assertEquals(QuoteDeduplicator.deduplicate(input), QuoteDeduplicator.deduplicate(input))
    }

    // ---- 冻结常量（沿用既有实现，不新增口径） ----

    /** 最短可比长度钉当前取值；取值先例见状态件 KDoc，本件不另立数字。 */
    @Test
    fun pin_frozenConstant_minComparableLength() {
        // QuoteDedupState.kt:40 MIN_COMPARABLE_LENGTH = 2（兜底对齐 AnnotationAnchor.kt:41 先例）
        assertEquals(2, MIN_COMPARABLE_LENGTH)
    }
}
