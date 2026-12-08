package io.legado.app.core.text.layout.xrefit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 注号与交叉引解析连线内核单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：空 id 跳过、空 marker 保留、负偏移钳位、类别不明归 UNKNOWN、
 * 缺页序标 chapterOnly、唯一命中 / 歧义取最前留痕 / 悬空保留 marker、重复留痕、
 * 偏移同章 / 跨章 / 反向 / 缺页返 null、统计与输入逐条对账。
 * 每条用例标注「改坏哪条生产规则会让它红」。
 */
class XrefitKernelTest {

    /** 夹具：注号；默认 id 合法、章 0、偏移 0、marker ①。 */
    private fun mark(id: String, ch: Int = 0, off: Int = 0, marker: String = "①") =
        NoteMark.parse(id, ch, off, marker)

    /** 夹具：目标；默认 NOTE、章 0、页 0。 */
    private fun target(id: String, kind: String = "NOTE", ch: Int = 0, page: Int = 0) =
        Target.parse(id, kind, ch, page)

    @Test
    fun `①noteId 为空判 invalid 且解析时整条跳过`() {
        val broken = mark("", marker = "①")
        assertTrue(broken.invalid)

        val results = Resolve.resolve(listOf(broken), listOf(target("")))
        // 空 id 连反查键都没有，不进连线结果，不占悬空名额。
        assertTrue(results.isEmpty())
    }

    @Test
    fun `②marker 为空标 blankMarker 但条目保留可命中`() {
        val bare = mark("n1", marker = "")
        assertTrue(bare.blankMarker)
        assertFalse(bare.invalid)

        val results = Resolve.resolve(listOf(bare), listOf(target("n1")))
        assertEquals(1, results.size)
        assertEquals(ResolveStatus.HIT, results.first().status)
        assertEquals("", results.first().mark.marker)
    }

    @Test
    fun `③charOffset 为负钳到 0 并标 clamped`() {
        val clamped = mark("n1", off = -5)
        assertEquals(0, clamped.charOffset)
        assertTrue(clamped.clamped)
        assertTrue(clamped.invalid)
    }

    @Test
    fun `④未知类别判 invalid 归 UNKNOWN 并标 assumed`() {
        val weird = target("t1", kind = "SOMETHING")
        assertEquals(TargetKind.UNKNOWN, weird.kind)
        assertTrue(weird.assumed)
        assertTrue(weird.invalid)
    }

    @Test
    fun `⑤pageIndex 为负且章序合法标 chapterOnly`() {
        val chapterOnly = target("t1", ch = 2, page = -1)
        assertTrue(chapterOnly.chapterOnly)
        assertFalse(chapterOnly.invalid)
    }

    @Test
    fun `⑥唯一命中标 hit 并选中该目标`() {
        val results = Resolve.resolve(
            listOf(mark("n1")),
            listOf(target("n1", ch = 0, page = 2)),
        )
        assertEquals(1, results.size)
        val result = results.first()
        assertEquals(ResolveStatus.HIT, result.status)
        val target = assertNotNull(result.target)
        assertEquals(2, target.pageIndex)
        assertEquals(1, result.candidates.size)
    }

    @Test
    fun `⑦多目标标 ambiguous 取章序最前且候选留痕`() {
        val later = target("n2", ch = 1, page = 0)
        val earlier = target("n2", ch = 0, page = 3)

        val results = Resolve.resolve(listOf(mark("n2")), listOf(later, earlier))
        assertEquals(1, results.size)
        val result = results.first()
        assertEquals(ResolveStatus.AMBIGUOUS, result.status)
        assertEquals(2, result.candidates.size)
        // 章序最前：ch0 那条先跳；同章再比页序，候选两条都留痕供复核。
        val target = assertNotNull(result.target)
        assertEquals(0, target.chapterIndex)
    }

    @Test
    fun `⑧无目标标 missing 且原样保留 marker 不静默丢注号`() {
        val results = Resolve.resolve(
            listOf(mark("n9", marker = "〔注〕")),
            emptyList(),
        )
        assertEquals(1, results.size)
        val result = results.first()
        assertEquals(ResolveStatus.MISSING, result.status)
        assertNull(result.target)
        assertEquals("〔注〕", result.mark.marker)
    }

    @Test
    fun `⑨同一注号重复解析第二条标 duplicate`() {
        val results = Resolve.resolve(
            listOf(mark("n1"), mark("n1")),
            listOf(target("n1")),
        )
        assertEquals(2, results.size)
        assertFalse(results.first().duplicate)
        assertTrue(results.last().duplicate)
    }

    @Test
    fun `⑩偏移同章 sameChapter 跨章 crossChapter 反向 backward 缺页 partial 返 null`() {
        val sameA = target("a", ch = 0, page = 1)
        val sameB = target("b", ch = 0, page = 3)
        val cross = target("c", ch = 2, page = 4)
        val chapterOnly = target("d", ch = 2, page = -1)

        val same = Offset.offset(sameA, sameB)
        assertTrue(same.sameChapter)
        assertFalse(same.crossChapter)
        assertEquals(2, same.deltaPages)

        val crossRes = Offset.offset(sameA, cross)
        assertTrue(crossRes.crossChapter)
        assertFalse(crossRes.sameChapter)
        assertFalse(crossRes.backward)

        val backward = Offset.offset(cross, sameA)
        assertTrue(backward.backward)
        assertTrue(backward.crossChapter)

        val partial = Offset.offset(sameA, chapterOnly)
        assertTrue(partial.partial)
        assertNull(partial.deltaPages)
    }

    @Test
    fun `⑪统计计数与输入逐条对账`() {
        val marks = listOf(
            mark("n1"),                                  // 命中
            mark("n2"),                                  // 歧义
            mark("n3"),                                  // 悬空
            mark("n4", marker = ""),                     // 空 marker 命中
            mark("", marker = "①"),                      // 无效：空 id
            mark("n6", off = -1),                        // 无效：负偏移钳位
        )
        val targets = listOf(
            target("n1", ch = 0, page = 1),
            target("n2", ch = 1, page = 0),
            target("n2", ch = 0, page = 3),
            target("n4", ch = 0, page = 0),
            target("tX", kind = "WEIRD"),                // 类别不明
            target("tY", ch = 2, page = -1),             // chapterOnly
        )
        val resolutions = Resolve.resolve(marks, targets)
        val offsets = listOf(
            Offset.offset(target("a", ch = 0, page = 1), target("b", ch = 0, page = 3)),
            Offset.offset(target("a", ch = 0, page = 1), target("c", ch = 2, page = 4)),
            Offset.offset(target("c", ch = 2, page = 4), target("a", ch = 0, page = 1)),
            Offset.offset(target("a", ch = 0, page = 1), target("d", ch = 2, page = -1)),
        )

        val stats = XrefStats.of(marks, targets, resolutions, offsets)

        assertEquals(6, stats.markCount)
        assertEquals(6, stats.targetCount)
        // 无效注号 2（空 id + 负偏移）+ 类别不明目标 1。
        assertEquals(3, stats.invalidCount)
        assertEquals(1, stats.assumedCount)
        assertEquals(1, stats.blankMarkerCount)
        assertEquals(1, stats.clampedCount)
        assertEquals(1, stats.chapterOnlyCount)
        assertEquals(2, stats.hitCount)
        assertEquals(1, stats.ambiguousCount)
        assertEquals(1, stats.missingCount)
        assertEquals(1, stats.danglingCount)
        assertEquals(0, stats.duplicateCount)
        assertEquals(1, stats.sameChapterCount)
        assertEquals(2, stats.crossChapterCount)
        assertEquals(1, stats.backwardCount)
        assertEquals(1, stats.partialCount)
        // 已解析 4 条：候选 1 + 2 + 0 + 1 = 4，平均 1.0。
        assertEquals(1.0, stats.averageHitTargets, 0.0001)
    }
}
