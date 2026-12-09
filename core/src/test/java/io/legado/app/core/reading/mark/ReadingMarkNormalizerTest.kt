package io.legado.app.core.reading.mark

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ReadingMarkNormalizer] 阅读标记归一化单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件口径：身份缺失、目录为空、章号越界、负偏移显式分流；正常态记录原样保留；
 * 空 id、空标签与章号端点等极端值逐条覆盖。每条用例标注「改坏哪条规则会让它红」。
 */
class ReadingMarkNormalizerTest {

    /** 夹具快捷发起归一化。 */
    private fun normalize(
        id: String = "m1",
        chapter: Int = 2,
        offset: Int = 18,
        label: String = "注",
        chapterCount: Int = 10,
        atMs: Long = 5_000,
    ) = ReadingMarkNormalizer.normalize(
        ReadingMark(id, chapter, offset, label, atMs),
        chapterCount,
        atMs,
    )

    @Test
    fun `合法标记归一化通过`() {
        // 红点：合法标记被误判分流，或归一后字段被改写。
        val result = normalize()
        assertTrue(result is ReadingMarkResult.Normalized)
        val normalized = result as ReadingMarkResult.Normalized
        assertEquals("m1", normalized.mark.id)
        assertEquals(2, normalized.mark.chapterIndex)
        assertEquals(18, normalized.mark.charOffset)
        assertEquals(5_000, normalized.atMs)
    }

    @Test
    fun `空 id 分流 MarkEmpty`() {
        // 红点：空 id 标记通过校验，落库后无法定位删除。
        val result = normalize(id = "")
        assertTrue(result is ReadingMarkResult.MarkEmpty)
        assertTrue((result as ReadingMarkResult.MarkEmpty).reason.isNotBlank())
    }

    @Test
    fun `全空白 id 分流 MarkEmpty`() {
        // 红点：纯空白 id 被当成合法身份。
        val result = normalize(id = "   ")
        assertTrue(result is ReadingMarkResult.MarkEmpty)
        assertTrue((result as ReadingMarkResult.MarkEmpty).reason.isNotBlank())
    }

    @Test
    fun `目录为零分流 CatalogInvalid`() {
        // 红点：空目录未拦截，章号失去对照基准。
        val result = normalize(chapterCount = 0)
        assertTrue(result is ReadingMarkResult.CatalogInvalid)
        assertTrue((result as ReadingMarkResult.CatalogInvalid).reason.isNotBlank())
    }

    @Test
    fun `目录为负分流 CatalogInvalid`() {
        // 红点：负目录规模未拦截，区间判断反向。
        val result = normalize(chapterCount = -1)
        assertTrue(result is ReadingMarkResult.CatalogInvalid)
        assertTrue((result as ReadingMarkResult.CatalogInvalid).reason.isNotBlank())
    }

    @Test
    fun `章号为负分流 ChapterOutOfRange`() {
        // 红点：负章号未拦截，定位落到目录之前。
        val result = normalize(chapter = -1)
        assertTrue(result is ReadingMarkResult.ChapterOutOfRange)
        assertTrue((result as ReadingMarkResult.ChapterOutOfRange).reason.isNotBlank())
    }

    @Test
    fun `章号等于目录规模端点越界分流 ChapterOutOfRange`() {
        // 红点：chapterIndex == chapterCount 端点漏判，章号超出末章。
        val result = normalize(chapter = 3, chapterCount = 3)
        assertTrue(result is ReadingMarkResult.ChapterOutOfRange)
        assertTrue((result as ReadingMarkResult.ChapterOutOfRange).reason.isNotBlank())
    }

    @Test
    fun `负偏移分流 OffsetInvalid`() {
        // 红点：负偏移未拦截，章内定位落到章首之前。
        val result = normalize(offset = -1)
        assertTrue(result is ReadingMarkResult.OffsetInvalid)
        assertTrue((result as ReadingMarkResult.OffsetInvalid).reason.isNotBlank())
    }

    @Test
    fun `空标签允许通过归一化`() {
        // 红点：空标签被误判坏数据，合法无标签标记被拒。
        val result = normalize(label = "")
        val normalized = result as ReadingMarkResult.Normalized
        assertEquals("", normalized.mark.label)
    }

    @Test
    fun `同输入两次调用结果逐字一致`() {
        // 红点：校验顺序或字段拷贝含不确定行为，两次输出不等。
        val first = normalize()
        val second = normalize()
        assertEquals(first, second)
    }
}
