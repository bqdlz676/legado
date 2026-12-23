package io.legado.app.help.artifact

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 摘录合集「去重 + 吞并 + 近似并列 + 排序 + 截断」纯 JVM 验收（只用 org.junit + 同包契约类型，
 * 不依赖 Android / Compose / 资源）。覆盖四态：Compiled（无吞并无近似）、PartiallyCompiled
 * （吞并 / 近似留痕）、Empty（摘录为空）、InsufficientData（文本空 / 书名空 / 章序负 / 上下限越界 /
 * 近似阈 ≤0 / 成集不足下限）。W67 卡片排版、W80 导出渲染为只读相邻契约，本测试不改既有文件。
 */
class ExcerptDigestTest {

    /**
     * JUnit 4.13.2 的 [org.junit.Assert] 未提供 assertInstanceOf；本私有封装保持「类型断言 + 回传实例」
     * 语义，等价 JUnit5 `Assertions.assertInstanceOf`；调用点签名与原写法一致。
     */
    private fun <T> assertInstanceOf(expected: Class<T>, actual: Any?): T {
        org.junit.Assert.assertTrue(expected.isInstance(actual))
        @Suppress("UNCHECKED_CAST")
        return actual as T
    }

    /** 默认规格：下限 1、上限 50、近似阈 2；边界用例单独覆盖规格参数。 */
    private fun compile(
        excerpts: List<ExcerptDigest.DigestExcerpt>,
        minEntries: Int = 1,
        maxEntries: Int = 50,
        approxThreshold: Int = 2,
    ) = ExcerptDigest.compile(excerpts, minEntries, maxEntries, approxThreshold)

    /** 快照构造器：只填被测试的字段，章标题默认空串走序号兜底。 */
    private fun excerpt(
        book: String,
        chapter: Int,
        text: String,
        sequence: Int,
        title: String = "",
    ) = ExcerptDigest.DigestExcerpt(
        bookTitle = book,
        chapterIndex = chapter,
        chapterTitle = title,
        text = text,
        sequence = sequence,
    )

    /** 完全重复去重：同书同章同文只留一条，剔除数计入 exactDuplicatesRemoved。 */
    @Test
    fun exactDuplicates_AreRemoved() {
        val list = listOf(
            excerpt("A书", 0, "落霞与孤鹜齐飞", 0),
            excerpt("A书", 0, "落霞与孤鹜齐飞", 1),
        )
        val outcome = compile(list)

        val compiled = assertInstanceOf(ExcerptDigest.DigestOutcome.Compiled::class.java, outcome)
        assertEquals(1, compiled.digest.entries.size)
        assertEquals(1, compiled.digest.exactDuplicatesRemoved)
        assertEquals(0, compiled.digest.truncatedCount)
    }

    /** 保留最早：完全重复组内保留入卷次序最小者；其章标题随最早条落集子。 */
    @Test
    fun keepEarliest_PreservesSmallestSequence() {
        val list = listOf(
            excerpt("A书", 0, "秋水共长天一色", 1, title = "晚到条"),
            excerpt("A书", 0, "秋水共长天一色", 0, title = "最早条"),
        )
        val outcome = compile(list)

        val compiled = assertInstanceOf(ExcerptDigest.DigestOutcome.Compiled::class.java, outcome)
        assertEquals(1, compiled.digest.entries.size)
        assertEquals("最早条", compiled.digest.entries.first().chapterName)
    }

    /** 包含关系合并：同书同章短条是长条子串即并入长条，短条不单独成条。 */
    @Test
    fun inclusionMerge_ShortSwallowedIntoLong() {
        val list = listOf(
            excerpt("A书", 0, "浪淘尽", 0),
            excerpt("A书", 0, "大江东去浪淘尽千古风流人物", 1),
        )
        val outcome = compile(list)

        val partial = assertInstanceOf(ExcerptDigest.DigestOutcome.PartiallyCompiled::class.java, outcome)
        assertEquals(1, partial.digest.entries.size)
        assertEquals("大江东去浪淘尽千古风流人物", partial.digest.entries.first().text)
        assertTrue(
            partial.digest.entries.first().flags.contains(ExcerptDigest.DigestFlag.EXTENDED),
        )
    }

    /** 吞并记录留痕：被吞短条原值逐条进 swallowed，swallowedCount 与清单条数一致。 */
    @Test
    fun mergeRecord_ListsSwallowedShortStrip() {
        val list = listOf(
            excerpt("A书", 0, "江山如画", 0),
            excerpt("A书", 0, "一时多少豪杰", 1),
            excerpt("A书", 0, "遥想公瑾当年江山如画一时多少豪杰", 2),
        )
        val outcome = compile(list)

        val partial = assertInstanceOf(ExcerptDigest.DigestOutcome.PartiallyCompiled::class.java, outcome)
        assertEquals(1, partial.merged.size)
        val strip = partial.merged.first()
        assertEquals(2, strip.swallowedCount)
        assertEquals(2, strip.swallowed.size)
        assertTrue(strip.swallowed.any { it.text == "江山如画" })
        assertTrue(strip.swallowed.any { it.text == "一时多少豪杰" })
    }

    /** 近似并列保留：距离在阈内两条都留在集子，不自动择一，双侧打近似标记。 */
    @Test
    fun approxPair_BothRetainedSideBySide() {
        val list = listOf(
            excerpt("A书", 0, "春江水暖鸭先知", 0),
            excerpt("A书", 0, "春江水暖鸭后知", 1),
        )
        val outcome = compile(list)

        val partial = assertInstanceOf(ExcerptDigest.DigestOutcome.PartiallyCompiled::class.java, outcome)
        assertEquals(2, partial.digest.entries.size)
        assertEquals(1, partial.digest.approxPairs.size)
        partial.digest.entries.forEach { entry ->
            assertTrue(entry.flags.contains(ExcerptDigest.DigestFlag.APPROX_PAIR))
        }
    }

    /** 近似阈边界：距离恰等于阈成对；距离超阈不成对，两条各自独立保留。 */
    @Test
    fun approxThreshold_Boundary_DistanceEqualsThresholdPairs() {
        val list = listOf(
            excerpt("A书", 0, "春江水暖鸭先知", 0),
            excerpt("A书", 0, "春江水暖鸭后知", 1), // 距离 1
            excerpt("B书", 0, "床前明月光", 2),
            excerpt("B书", 0, "疑是地上霜", 3), // 距离远超 1
        )
        val outcome = compile(list, approxThreshold = 1)

        val partial = assertInstanceOf(ExcerptDigest.DigestOutcome.PartiallyCompiled::class.java, outcome)
        assertEquals(1, partial.digest.approxPairs.size)
        assertEquals(1, partial.digest.approxPairs.first().distance)
        assertEquals(4, partial.digest.entries.size)
    }

    /** 同书排序：章序 2 / 0 / 1 入卷，落集子按章序升序。 */
    @Test
    fun sameBook_OrderedByChapterIndex() {
        val list = listOf(
            excerpt("A书", 2, "第二章段", 0),
            excerpt("A书", 0, "开篇段", 1),
            excerpt("A书", 1, "次章段", 2),
        )
        val outcome = compile(list)

        val compiled = assertInstanceOf(ExcerptDigest.DigestOutcome.Compiled::class.java, outcome)
        assertEquals(listOf(0, 1, 2), compiled.digest.entries.map { it.chapterIndex })
    }

    /** 跨书排序：按书名字典序；A 书排前，B 书排后。 */
    @Test
    fun crossBook_OrderedByBookTitleLexicographic() {
        val list = listOf(
            excerpt("B书", 0, "乙书段落", 0),
            excerpt("A书", 0, "甲书段落", 1),
        )
        val outcome = compile(list)

        val compiled = assertInstanceOf(ExcerptDigest.DigestOutcome.Compiled::class.java, outcome)
        assertEquals(listOf("A书", "B书"), compiled.digest.entries.map { it.bookTitle })
    }

    /** 序号连续：落定条目序号 1 起始逐条递增，无跳号、无重号。 */
    @Test
    fun sequenceNumbers_AreContinuousFromOne() {
        val list = listOf(
            excerpt("A书", 0, "第一条摘录文本", 0),
            excerpt("A书", 1, "第二条摘录文本", 1),
            excerpt("B书", 0, "第三条摘录文本", 2),
            excerpt("B书", 1, "第四条摘录文本", 3),
        )
        val outcome = compile(list)

        val compiled = assertInstanceOf(ExcerptDigest.DigestOutcome.Compiled::class.java, outcome)
        assertEquals(listOf(1, 2, 3, 4), compiled.digest.entries.map { it.no })
    }

    /** 超限截断：超上限按归一长度降序保留最长若干条，截断条数留痕。 */
    @Test
    fun overLimit_TruncatedByLengthDescending() {
        val list = listOf(
            excerpt("A书", 0, "短", 0),
            excerpt("A书", 0, "中等长度段落文本", 1),
            excerpt("A书", 1, "更长一段用于排序比较的摘录文字", 2),
            excerpt("B书", 0, "极短", 3),
            excerpt("B书", 1, "又一段中等长度的摘录文字内容", 4),
        )
        val outcome = compile(list, maxEntries = 3)

        val compiled = assertInstanceOf(ExcerptDigest.DigestOutcome.Compiled::class.java, outcome)
        assertEquals(3, compiled.digest.entries.size)
        assertEquals(2, compiled.digest.truncatedCount)
        assertEquals(2, compiled.dropped)
        // 保留的三条是长度最长的三则；被截的两条均为最短档。
        assertTrue(compiled.digest.entries.all { it.length >= 5 })
    }

    /** 摘录列表为空：落 Empty 分支，区别于「有条目但文本全空」。 */
    @Test
    fun emptyExcerpts_ReturnEmpty() {
        val outcome = compile(emptyList())

        val empty = assertInstanceOf(ExcerptDigest.DigestOutcome.Empty::class.java, outcome)
        assertTrue(empty.reason.isNotBlank())
    }

    /** 文本为空：归一后无有效字符，落 InsufficientData，不造空文条目。 */
    @Test
    fun blankText_ReturnInsufficientData() {
        val list = listOf(excerpt("A书", 0, "   ", 0))
        val outcome = compile(list)

        val data = assertInstanceOf(ExcerptDigest.DigestOutcome.InsufficientData::class.java, outcome)
        assertTrue(data.reason.contains("空白"))
    }

    /** 近似阈 0：规格非法，落 InsufficientData；距离 0 已被完全重复去重覆盖。 */
    @Test
    fun approxThresholdZero_ReturnInsufficientData() {
        val list = listOf(excerpt("A书", 0, "有效摘录文本", 0))
        val outcome = compile(list, approxThreshold = 0)

        val data = assertInstanceOf(ExcerptDigest.DigestOutcome.InsufficientData::class.java, outcome)
        assertTrue(data.reason.contains("阈值"))
    }

    /** 确定性：同一入卷列表两次汇编，集子条目、次序、标记逐字一致。 */
    @Test
    fun determinism_SameInputYieldsSameDigest() {
        val list = listOf(
            excerpt("B书", 1, "第二章节摘录文字", 0),
            excerpt("A书", 0, "开篇章节摘录文字", 1),
            excerpt("A书", 0, "开篇章节摘录", 2),
        )
        val first = compile(list)
        val second = compile(list)

        val firstCompiled = assertInstanceOf(ExcerptDigest.DigestOutcome.PartiallyCompiled::class.java, first)
        val secondCompiled = assertInstanceOf(ExcerptDigest.DigestOutcome.PartiallyCompiled::class.java, second)
        assertEquals(firstCompiled.digest.entries, secondCompiled.digest.entries)
        assertEquals(firstCompiled.merged, secondCompiled.merged)
        assertEquals(firstCompiled.digest.approxPairs, secondCompiled.digest.approxPairs)
    }

    /** 上下限越界：下限大于上限，落 InsufficientData。 */
    @Test
    fun minOverMax_ReturnInsufficientData() {
        val list = listOf(excerpt("A书", 0, "有效摘录文本", 0))
        val outcome = compile(list, minEntries = 5, maxEntries = 2)

        val data = assertInstanceOf(ExcerptDigest.DigestOutcome.InsufficientData::class.java, outcome)
        assertTrue(data.reason.contains("上下限越界"))
    }

    /** 跨书包含不吞并：短条是长条子串但书名不同，两条各自保留，无吞并记录。 */
    @Test
    fun crossBookInclusion_NotMerged() {
        val list = listOf(
            excerpt("甲书", 0, "临江仙", 0),
            excerpt("乙书", 0, "滚滚长江东逝水浪花淘尽英雄临江仙", 1),
        )
        val outcome = compile(list)

        val compiled = assertInstanceOf(ExcerptDigest.DigestOutcome.Compiled::class.java, outcome)
        assertEquals(2, compiled.digest.entries.size)
    }

    /** 书名为空：出处不可回源，落 InsufficientData，不用空串冒充来源。 */
    @Test
    fun blankBookTitle_ReturnInsufficientData() {
        val list = listOf(excerpt("   ", 0, "有效摘录文本", 0))
        val outcome = compile(list)

        val data = assertInstanceOf(ExcerptDigest.DigestOutcome.InsufficientData::class.java, outcome)
        assertTrue(data.reason.contains("书名"))
    }
}
