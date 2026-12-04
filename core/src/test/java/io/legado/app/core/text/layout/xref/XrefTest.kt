package io.legado.app.core.text.layout.xref

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 引文锚建立、去重、解析与降级单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单①–⑪：坐标负值 invalid、空稳定键 weak、索引按 (章,偏移) 排序、同位置留最长
 * excerpt 计 dupDropped、空表标 empty、超章长钳章末 clamped、无分页表 noPaging、
 * stableKey 命中重建、找不到降级章首 fallbackHead、多处命中就近 ambiguous、统计与输入一致；
 * 附窗口回落、excerpt 兜底、章序越界钳制、本章未分页。
 */
class XrefTest {

    // ① chapterIndex / charOffset 负值判 invalid
    @Test
    fun `① 章序或偏移为负判 invalid`() {
        val badChapter = XrefAnchor(chapterIndex = -1, charOffset = 0, stableKey = "k")
        val badOffset = XrefAnchor(chapterIndex = 0, charOffset = -3, stableKey = "k")

        assertTrue(badChapter.invalid)
        assertTrue(badOffset.invalid)
        assertEquals(AnchorStatus.INVALID, badChapter.status)
        assertEquals(AnchorStatus.INVALID, badOffset.status)
        assertFalse(badChapter.weak)
    }

    // ② 空 stableKey 判 weak（只能按章回落）
    @Test
    fun `② 稳定键为空判 weak`() {
        val weak = XrefAnchor(chapterIndex = 2, charOffset = 11, stableKey = "", excerpt = "片段")

        assertFalse(weak.invalid)
        assertTrue(weak.weak)
        assertEquals(AnchorStatus.WEAK, weak.status)
    }

    // ③ 索引用 (章, 偏移) 排序
    @Test
    fun `③ 索引按章序再按字偏移升序`() {
        val anchors = listOf(
            XrefAnchor(1, 9, "k1"),
            XrefAnchor(0, 3, "k2"),
            XrefAnchor(1, 2, "k3"),
            XrefAnchor(0, 7, "k4"),
        )

        val index = AnchorIndex.index(anchors)

        assertFalse(index.empty)
        assertEquals(
            listOf(0 to 3, 0 to 7, 1 to 2, 1 to 9),
            index.anchors.map { it.chapterIndex to it.charOffset },
        )
    }

    // ④ 同位置保留最长 excerpt，其余计 dupDropped
    @Test
    fun `④ 同位置留最长片段其余计入 dupDropped`() {
        val anchors = listOf(
            XrefAnchor(0, 0, "k1", excerpt = "短"),
            XrefAnchor(0, 0, "k2", excerpt = "更长的引文片段"),
            XrefAnchor(0, 0, "k3", excerpt = "中"),
            XrefAnchor(2, 5, "k4", excerpt = "独立一条"),
        )

        val index = AnchorIndex.index(anchors)

        assertEquals(2, index.anchors.size)
        assertEquals(2, index.dupDropped)
        val kept = index.anchors.first { it.chapterIndex == 0 && it.charOffset == 0 }
        assertEquals("更长的引文片段", kept.excerpt)
    }

    // ⑤ 空表标 empty
    @Test
    fun `⑤ 空输入索引标 empty 且不臆造锚`() {
        val index = AnchorIndex.index(emptyList())

        assertTrue(index.empty)
        assertTrue(index.anchors.isEmpty())
        assertEquals(0, index.dupDropped)
    }

    // ⑥ 偏移超章长钳到章末标 clamped
    @Test
    fun `⑥ 偏移超章长钳到章末并标 clamped`() {
        val anchor = XrefAnchor(0, 25, "k")
        val pages = listOf(listOf(PageRange(0, 10)))

        val result = Resolve.resolve(anchor, chapterLengths = listOf(10), paginatedPages = pages)

        assertEquals(0, result.chapterIndex)
        assertEquals(9, result.charOffset)
        assertEquals(0, result.pageIndex)
        assertTrue(result.clamped)
        assertFalse(result.noPaging)
    }

    // ⑦ 无分页表标 noPaging
    @Test
    fun `⑦ 分页表缺失只给章与偏移标 noPaging`() {
        val anchor = XrefAnchor(0, 4, "k")

        val result = Resolve.resolve(anchor, chapterLengths = listOf(10), paginatedPages = null)

        assertEquals(0, result.chapterIndex)
        assertEquals(4, result.charOffset)
        assertNull(result.pageIndex)
        assertTrue(result.noPaging)
        assertFalse(result.clamped)
    }

    // ⑧ stableKey 命中重建偏移
    @Test
    fun `⑧ 稳定键命中重建到对应字偏移`() {
        val text = "abcdefghijklmnopqrstuvwxyz"
        val anchor = XrefAnchor(0, 6, stableKey = "ghi")

        val result = Rebuild.rebuild(anchor, text, windowChars = 200)

        assertEquals(6, result.charOffset)
        assertFalse(result.fallbackHead)
        assertFalse(result.ambiguous)
        assertEquals(1, result.hitCount)
        assertFalse(result.clamped)
    }

    // ⑨ 找不到降级章首标 fallbackHead
    @Test
    fun `⑨ 章内找不到降级章首标 fallbackHead`() {
        val text = "abcdefghijklmnopqrstuvwxyz"
        val anchor = XrefAnchor(0, 10, stableKey = "zzz", excerpt = "缺位片段")

        val result = Rebuild.rebuild(anchor, text, windowChars = 200)

        assertEquals(0, result.charOffset)
        assertTrue(result.fallbackHead)
        assertFalse(result.ambiguous)
        assertEquals(0, result.hitCount)
    }

    // ⑩ 多处命中取最靠近原偏移标 ambiguous
    @Test
    fun `⑩ 多处命中就近取一条并标 ambiguous`() {
        val text = "abababab"
        val anchor = XrefAnchor(0, 5, stableKey = "ab")

        val result = Rebuild.rebuild(anchor, text, windowChars = 200)

        assertEquals(4, result.charOffset)
        assertTrue(result.ambiguous)
        assertFalse(result.fallbackHead)
        assertEquals(4, result.hitCount)
    }

    // ⑪ 统计与输入一致
    @Test
    fun `⑪ 统计口径与登记解析重建输入一致`() {
        val ok = XrefAnchor(0, 1, "k1", excerpt = "abc")
        val weak = XrefAnchor(1, 2, "", excerpt = "xy")
        val invalid = XrefAnchor(-1, 0, "k3", excerpt = "z")

        val builder = XrefStatsBuilder()
        builder.record(ok)
        builder.record(weak)
        builder.record(invalid)

        builder.recordIndex(AnchorIndex.index(listOf(ok, ok.copy(stableKey = "k1b"))))
        builder.recordIndex(AnchorIndex.index(emptyList()))

        builder.recordResolve(
            Resolve.resolve(XrefAnchor(0, 99, "k"), listOf(10), listOf(listOf(PageRange(0, 10)))),
        )
        builder.recordResolve(
            Resolve.resolve(XrefAnchor(0, 1, "k"), listOf(10), null),
        )

        builder.recordRebuild(
            Rebuild.rebuild(XrefAnchor(0, 0, "absent"), "abc", 200),
        )
        builder.recordRebuild(
            Rebuild.rebuild(XrefAnchor(0, 5, "ab"), "ababab", 200),
        )
        builder.recordRebuild(
            Rebuild.rebuild(XrefAnchor(0, 6, "ghi"), "abcdefghij", 0),
        )

        val stats = builder.build()

        assertEquals(3, stats.anchorCount)
        assertEquals(1, stats.invalidCount)
        assertEquals(1, stats.weakCount)
        assertEquals(1, stats.dupDropped)
        assertEquals(1, stats.emptyCount)
        assertEquals(1, stats.noPagingCount)
        assertEquals(1, stats.fallbackHeadCount)
        assertEquals(1, stats.ambiguousCount)
        // 窗口回落 1 次 + 解析钳制 1 次
        assertEquals(2, stats.clampedCount)
        assertEquals(2.0, stats.avgExcerptLength, 1e-9)
    }

    // 附：窗口 0 / 负回落默认 200 并标 clamped
    @Test
    fun `附 非法窗口回落默认半径并标 clamped`() {
        val text = "abcdefghij"
        val anchor = XrefAnchor(0, 6, stableKey = "ghi")

        val result = Rebuild.rebuild(anchor, text, windowChars = -12)

        assertTrue(result.clamped)
        assertEquals(6, result.charOffset)
        assertFalse(result.fallbackHead)
    }

    // 附：稳定键为空时用 excerpt 兜底命中
    @Test
    fun `附 稳定键为空退回 excerpt 命中`() {
        val text = "春江潮水连海平"
        val anchor = XrefAnchor(0, 2, stableKey = "", excerpt = "潮水")

        val result = Rebuild.rebuild(anchor, text, windowChars = 50)

        assertEquals(2, result.charOffset)
        assertFalse(result.fallbackHead)
        assertFalse(result.ambiguous)
    }

    // 附：章序越界钳到末章并标 clamped
    @Test
    fun `附 章序超界钳到末章标 clamped`() {
        val anchor = XrefAnchor(chapterIndex = 9, charOffset = 0, stableKey = "k")

        val result = Resolve.resolve(anchor, chapterLengths = listOf(10, 20), paginatedPages = null)

        assertEquals(1, result.chapterIndex)
        assertTrue(result.clamped)
        assertTrue(result.noPaging)
    }

    // 附：本章未分页按 noPaging 降级
    @Test
    fun `附 本章分页表缺失标 noPaging`() {
        val anchor = XrefAnchor(1, 3, "k")
        val pages = listOf(listOf(PageRange(0, 10))) // 只铺了第 0 章

        val result = Resolve.resolve(anchor, chapterLengths = listOf(10, 10), paginatedPages = pages)

        assertEquals(1, result.chapterIndex)
        assertEquals(3, result.charOffset)
        assertNull(result.pageIndex)
        assertTrue(result.noPaging)
    }
}
