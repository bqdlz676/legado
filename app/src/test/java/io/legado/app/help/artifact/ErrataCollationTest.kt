package io.legado.app.help.artifact

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 版本勘误对照纯 JVM 验收（只用 org.junit + java.*，不依赖 Android / Compose / 资源）。
 *
 * 覆盖：单字改、增字、删字、多段差异、三方不一致、差异超阈整章标记、上下文带出、无差异、
 * 任一侧为空拒绝、章数不匹配、上下文负拒绝、差异阈负拒绝、确定性、差异段不重叠、章对齐
 * 失败、整版分歧（Divergent）。既有 W64 [QuotationProvenance]、W66 [ChapterAnchorIndex]
 * 契约只读参考，本测试不改既有文件。
 */
class ErrataCollationTest {

    /**
     * JUnit 4.13.2 的 [org.junit.Assert] 未提供 assertInstanceOf；本私有封装保持「类型断言 + 回传实例」
     * 语义，等价 JUnit5 `Assertions.assertInstanceOf`；调用点签名与原写法一致。
     */
    private fun <T> assertInstanceOf(expected: Class<T>, actual: Any?): T {
        org.junit.Assert.assertTrue(expected.isInstance(actual))
        @Suppress("UNCHECKED_CAST")
        return actual as T
    }

    private fun revision(edition: String, vararg chapters: Pair<String, String>) =
        Revision(edition = edition, chapters = chapters.map { ChapterBody(it.first, it.second) })

    @Test
    fun `单字改输出改类差异段且两侧文字逐字对应`() {
        val base = revision("底本", "关雎" to "关关雎鸠在河之洲")
        val other = revision("他本", "关雎" to "关关雎鸠在河之州")

        val result = ErrataCollation.collate(base, other)

        assertInstanceOf(ErrataResult.Collated::class.java, result)
        val collated = result as ErrataResult.Collated
        assertEquals(1, collated.diffs.size)
        val segment = collated.diffs.first()
        assertEquals(EditKind.Changed, segment.kind)
        assertEquals("洲", segment.baseText)
        assertEquals("州", segment.otherText)
        assertEquals(0, segment.variants.size)
    }

    @Test
    fun `他版多出字输出增类差异段底版段内为空`() {
        val base = revision("底本", "樛木" to "山有木兮")
        val other = revision("他本", "樛木" to "山有木兮木有枝")

        val result = ErrataCollation.collate(base, other)

        val collated = result as ErrataResult.Collated
        assertEquals(1, collated.diffs.size)
        val segment = collated.diffs.first()
        assertEquals(EditKind.Inserted, segment.kind)
        assertEquals("", segment.baseText)
        assertEquals("木有枝", segment.otherText)
    }

    @Test
    fun `底版有字他版脱落输出删类差异段他版段内为空`() {
        val base = revision("底本", "樛木" to "山有木兮木有枝")
        val other = revision("他本", "樛木" to "山有木兮")

        val result = ErrataCollation.collate(base, other)

        val collated = result as ErrataResult.Collated
        assertEquals(1, collated.diffs.size)
        val segment = collated.diffs.first()
        assertEquals(EditKind.Deleted, segment.kind)
        assertEquals("木有枝", segment.baseText)
        assertEquals("", segment.otherText)
    }

    @Test
    fun `同章两处相隔差异切成两段且互不重叠`() {
        val base = revision("底本", "甲乙" to "甲乙丙丁戊己庚辛")
        val other = revision("他本", "甲乙" to "甲X丙丁戊己庚Y辛")

        val result = ErrataCollation.collate(base, other, diffThreshold = 100)

        val collated = result as ErrataResult.Collated
        assertEquals(2, collated.diffs.size)
        val first = collated.diffs[0]
        val second = collated.diffs[1]
        assertTrue(first.baseSpan.endExclusive <= second.baseSpan.start)
    }

    @Test
    fun `第三版与两版均不一致时并列三方表并记三方冲突数`() {
        val base = revision("底本", "关雎" to "关关雎鸠在河之洲")
        val other = revision("他本", "关雎" to "关关雎鸠在河之州")
        val third = revision("第三本", "关雎" to "关关雎鸠在河之舟")

        val result = ErrataCollation.collate(base, other, third)

        val collated = result as ErrataResult.Collated
        assertEquals(1, collated.diffs.size)
        val segment = collated.diffs.first()
        assertEquals(1, segment.variants.size)
        assertEquals("第三本", segment.variants.first().edition)
        assertEquals("舟", segment.variants.first().text)
        assertEquals(1, collated.stats.threeWayConflictCount)
    }

    @Test
    fun `单章差异超阈整章跳过不逐字展开走Aligned`() {
        // 生产口径：全部章超阈落 Divergent；部分章跳过、其余章逐字对照才落 Aligned。
        // 夹具补一章两版逐字一致的章，保住「部分跳过」的 Aligned 分支。
        val base = revision(
            "底本",
            "千字文" to "天地玄黄宇宙洪荒日月盈昃辰宿列张",
            "鹿鸣" to "呦呦鹿鸣食野之苹",
        )
        val other = revision(
            "他本",
            "千字文" to "天地玄红宇宙洪仓日月盈昃辰宿列张",
            "鹿鸣" to "呦呦鹿鸣食野之苹",
        )

        val result = ErrataCollation.collate(base, other, diffThreshold = 2)

        assertInstanceOf(ErrataResult.Aligned::class.java, result)
        val aligned = result as ErrataResult.Aligned
        assertTrue(aligned.diffs.isEmpty())
        assertEquals(1, aligned.skipped.size)
        assertEquals("天地玄黄宇宙洪荒日月盈昃辰宿列张".length, aligned.skipped.first().baseLength)
        assertTrue(aligned.skipped.first().diffCharCount > 2)
    }

    @Test
    fun `差异段带出前后各N字上下文`() {
        val base = revision("底本", "采薇" to "昔我往矣杨柳依依雨雪")
        val other = revision("他本", "采薇" to "昔我往矣杨柳猗猗雨雪")

        val result = ErrataCollation.collate(base, other, contextWindow = 2)

        val collated = result as ErrataResult.Collated
        val segment = collated.diffs.first()
        assertTrue(segment.contextBefore.contains("杨柳"))
        assertTrue(segment.contextAfter.contains("雪"))
    }

    @Test
    fun `两版逐字一致走NoDiff且段数为零`() {
        val base = revision("底本", "鹿鸣" to "呦呦鹿鸣食野之苹")
        val other = revision("他本", "鹿鸣" to "呦呦鹿鸣食野之苹")

        val result = ErrataCollation.collate(base, other)

        assertInstanceOf(ErrataResult.NoDiff::class.java, result)
        val noDiff = result as ErrataResult.NoDiff
        assertEquals(0, noDiff.stats.segmentCount)
        assertEquals(0, noDiff.stats.changedCharCount)
    }

    @Test
    fun `任一侧章节为空显式拒绝走InsufficientData`() {
        val base = revision("底本")
        val other = revision("他本", "鹿鸣" to "呦呦鹿鸣")

        val result = ErrataCollation.collate(base, other)

        assertInstanceOf(ErrataResult.InsufficientData::class.java, result)
        assertTrue((result as ErrataResult.InsufficientData).reason.contains("为空"))
    }

    @Test
    fun `两版章数不匹配显式拒绝`() {
        val base = revision("底本", "一" to "甲", "二" to "乙")
        val other = revision("他本", "一" to "甲")

        val result = ErrataCollation.collate(base, other)

        val rejected = result as ErrataResult.InsufficientData
        assertTrue(rejected.reason.contains("章数不匹配"))
    }

    @Test
    fun `上下文长度为负显式拒绝`() {
        val base = revision("底本", "一" to "甲")
        val other = revision("他本", "一" to "甲")

        val result = ErrataCollation.collate(base, other, contextWindow = -1)

        val rejected = result as ErrataResult.InsufficientData
        assertTrue(rejected.reason.contains("上下文长度为负"))
    }

    @Test
    fun `差异阈为负显式拒绝`() {
        val base = revision("底本", "一" to "甲")
        val other = revision("他本", "一" to "甲")

        val result = ErrataCollation.collate(base, other, diffThreshold = -1)

        val rejected = result as ErrataResult.InsufficientData
        assertTrue(rejected.reason.contains("差异阈为负"))
    }

    @Test
    fun `同输入两次调用结果一致确定性可复现`() {
        val base = revision("底本", "关雎" to "关关雎鸠在河之洲")
        val other = revision("他本", "关雎" to "关关雎鸠在河之州")

        val first = ErrataCollation.collate(base, other)
        val second = ErrataCollation.collate(base, other)

        assertEquals(first, second)
    }

    @Test
    fun `展开差异段按章序与段序排列底版区间互不重叠`() {
        val base = revision("底本", "采薇" to "昔我往矣杨柳依依今我来思雨雪霏霏")
        val other = revision("他本", "采薇" to "昔我往矣杨柳猗猗今我来思雨雪霏菲")

        val result = ErrataCollation.collate(base, other, diffThreshold = 100)

        val collated = result as ErrataResult.Collated
        val spans = collated.diffs.map { it.baseSpan }
        spans.zipWithNext { prev, next -> assertTrue(prev.endExclusive <= next.start) }
    }

    @Test
    fun `底版出现重名章无法唯一配对显式拒绝对齐失败`() {
        val base = revision("底本", "诗话" to "甲", "诗话" to "乙")
        val other = revision("他本", "诗话" to "甲", "诗话" to "乙")

        val result = ErrataCollation.collate(base, other)

        val rejected = result as ErrataResult.InsufficientData
        assertTrue(rejected.reason.contains("章对齐失败"))
    }

    @Test
    fun `全部章节超阈走Divergent只给章级统计清单`() {
        val base = revision("底本", "一" to "天地玄黄", "二" to "日月盈昃")
        val other = revision("他本", "一" to "天地玄红", "二" to "日月盈仄")

        val result = ErrataCollation.collate(base, other, diffThreshold = 1)

        assertInstanceOf(ErrataResult.Divergent::class.java, result)
        val divergent = result as ErrataResult.Divergent
        assertEquals(2, divergent.chapters.size)
        assertEquals(2, divergent.stats.skippedChapters)
        assertEquals(0, divergent.stats.segmentCount)
    }
}
