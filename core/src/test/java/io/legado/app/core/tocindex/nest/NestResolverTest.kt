package io.legado.app.core.tocindex.nest

import io.legado.app.core.tocindex.nest.NestResult.EmptyCatalog
import io.legado.app.core.tocindex.nest.NestResult.InvalidEntry
import io.legado.app.core.tocindex.nest.NestResult.Nested
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [NestResolver] 卷-章两级回溯单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：正常归属、缺卷默认、层级夹紧、空标题占位、空目录、id 非法、
 * 章内序号、确定性、默认卷排序、卷标题回填。每条用例标注「改坏哪条生产规则会让它红」。
 */
class NestResolverTest {

    /** 夹具快捷构造输入条目；offset 即原始顺序下标。 */
    private fun entry(id: String, title: String, level: Int, offset: Int): NestEntry =
        NestEntry(entryId = id, title = title, level = level, rawOffset = offset)

    /** 夹具快捷发起回溯；时刻入参固定，本层不读系统钟。 */
    private fun resolve(entries: List<NestEntry>, nowMs: Long = 1000L): NestResult =
        NestResolver.resolve(entries, nowMs)

    /** 夹具断言结果为 [Nested] 并取出卷分组；落非法态时直接由类型断言红。 */
    private fun nested(entries: List<NestEntry>): Nested = resolve(entries) as Nested

    @Test
    fun `两级正常归属卷章分组与归属卷正确`() {
        // 红点：章挂错卷、卷分组漏章 / 多行，归属 id 与章数断言会红。
        val result = nested(
            listOf(
                entry("v1", "卷一", 0, 0),
                entry("c1", "第一章", 1, 1),
                entry("c2", "第二章", 1, 2),
                entry("v2", "卷二", 0, 3),
                entry("c3", "第三章", 1, 4),
            ),
        )

        assertEquals(2, result.volumes.size)
        assertEquals(3, result.report.chapterCount)
        assertEquals("v1", result.volumes[0].volumeId)
        assertEquals(2, result.volumes[0].chapters.size)
        assertEquals("c1", result.volumes[0].chapters[0].entryId)
        assertEquals("v2", result.volumes[1].volumeId)
        assertEquals(1, result.volumes[1].chapters.size)
        assertEquals("c3", result.volumes[1].chapters[0].entryId)
        assertFalse(result.volumes[0].chapters[0].orphan)
    }

    @Test
    fun `章先于卷归入缺卷默认卷并记 orphan`() {
        // 红点：缺卷章被丢进首卷或整行丢弃，默认卷 id、orphan 与计数断言会红。
        val result = nested(
            listOf(
                entry("c1", "第一章", 1, 0),
                entry("v1", "卷一", 0, 1),
                entry("c2", "第二章", 1, 2),
            ),
        )

        assertEquals(2, result.volumes.size)
        assertEquals(NestPolicy.DEFAULT_VOLUME_ID, result.volumes[1].volumeId)
        assertEquals(1, result.volumes[1].chapters.size)
        assertTrue(result.volumes[1].chapters[0].orphan)
        assertEquals(1, result.report.missingVolumeCount)
        assertEquals(1, result.report.orphanChapterCount)
    }

    @Test
    fun `层级越界夹紧到两级并留痕`() {
        // 红点：跳级 / 负层级被静默放行或抛异常，修正计数与留痕条数断言会红。
        val result = nested(
            listOf(
                entry("a", "卷甲", -1, 0),
                entry("b", "章乙", 5, 1),
            ),
        )

        assertEquals(2, result.report.levelCorrectedCount)
        assertEquals(1, result.volumes.size)
        assertEquals(1, result.volumes[0].chapters.size)
        assertEquals(2, result.report.traces.size)
    }

    @Test
    fun `空标题按类别占位补位不丢行`() {
        // 红点：空标题行被丢弃，或占位文案 / 序号口径不符，标题与计数断言会红。
        val result = nested(
            listOf(
                entry("v1", "  ", 0, 0),
                entry("c1", "", 1, 1),
            ),
        )

        assertEquals("未命名·第1卷", result.volumes[0].title)
        assertEquals("未命名·第1章", result.volumes[0].chapters[0].title)
        assertEquals(2, result.report.blankTitleCount)
    }

    @Test
    fun `空目录落空目录态不降级兜底`() {
        // 红点：空表被猜成默认卷或落成功空行，类型断言会红。
        val result = resolve(emptyList())

        assertTrue(result is EmptyCatalog)
        assertTrue((result as EmptyCatalog).reason.isNotBlank())
    }

    @Test
    fun `空白 id 落条目非法态`() {
        // 红点：空白 id 条目被放行入列，类型与下标断言会红。
        val result = resolve(listOf(entry(" ", "无题", 0, 0)))

        assertTrue(result is InvalidEntry)
        assertEquals(0, (result as InvalidEntry).offset)
    }

    @Test
    fun `卷内章序号按原顺序编号`() {
        // 红点：章序号从 0 起或被重排，序号断言会红。
        val result = nested(
            listOf(
                entry("v1", "卷一", 0, 0),
                entry("c1", "第一章", 1, 1),
                entry("c2", "第二章", 1, 2),
                entry("c3", "第三章", 1, 3),
            ),
        )
        val chapters = result.volumes[0].chapters

        assertEquals(1, chapters[0].ordinalInVolume)
        assertEquals(2, chapters[1].ordinalInVolume)
        assertEquals(3, chapters[2].ordinalInVolume)
    }

    @Test
    fun `同输入两次回溯逐卷逐章一致确定性`() {
        // 红点：归属结果依赖遍历序或可变状态，两次结果不一致，assertEquals 会红。
        val tree = listOf(
            entry("v1", "卷一", 0, 0),
            entry("c1", "第一章", 1, 1),
            entry("v2", "卷二", 0, 2),
        )
        val first = nested(tree)
        val second = nested(tree)

        assertEquals(first.volumes, second.volumes)
        assertEquals(first.report, second.report)
    }

    @Test
    fun `缺卷默认卷排在真实卷之后`() {
        // 红点：默认卷插到真实卷之前，卷序 id 断言会红。
        val result = nested(
            listOf(
                entry("c1", "第一章", 1, 0),
                entry("v1", "卷一", 0, 1),
                entry("c2", "第二章", 1, 2),
            ),
        )

        assertEquals("v1", result.volumes[0].volumeId)
        assertEquals(NestPolicy.DEFAULT_VOLUME_ID, result.volumes[1].volumeId)
    }

    @Test
    fun `归属卷标题随卷回填到章`() {
        // 红点：章上归属卷标题 / id 留空或回填错卷，回填断言会红。
        val result = nested(
            listOf(
                entry("v1", "卷一", 0, 0),
                entry("c1", "第一章", 1, 1),
            ),
        )
        val chapter = result.volumes[0].chapters[0]

        assertEquals("卷一", chapter.volumeTitle)
        assertEquals("v1", chapter.volumeId)
    }
}
