package io.legado.app.core.a2.zipx2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * zipx2 三包件（EntryFactory / EntryPicker / ZipStatsRecorder）纯 JVM 单测。
 *
 * 断言回源生产件口径：独立 `..` 段判 unsafe 并留痕，点号文件名不误伤；
 * 超上限标 oversized，负尺寸留痕不单列；魔数命中为准，后缀冲突标 mismatch，
 * 别名后缀不误报；统计分项计数与平均大小对账。
 */
class ZipX2Test {

    private val pngHeader = listOf(0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
    private val jpegHeader = listOf(0xFF, 0xD8, 0xFF, 0xE0)

    /** 正常：普通路径、限额内条目不标记，方式原样保留。 */
    @Test
    fun normalEntryUnmarked() {
        val entry = EntryFactory.parse("book/chapter.txt", 1024L, Method.STORED)
        assertFalse(entry.unsafe)
        assertFalse(entry.oversized)
        assertEquals("", entry.reason)
        assertEquals(Method.STORED, entry.method)
    }

    /** 非法输入：开头上级段判 unsafe，留痕说明。 */
    @Test
    fun leadingParentSegmentIsUnsafe() {
        val entry = EntryFactory.parse("../secret.txt", 100L, Method.STORED)
        assertTrue(entry.unsafe)
        assertTrue(entry.reason.isNotEmpty())
    }

    /** 非法输入：中段独立 `..` 判 unsafe。 */
    @Test
    fun middleParentSegmentIsUnsafe() {
        val entry = EntryFactory.parse("a/../../b/c.txt", 100L, Method.STORED)
        assertTrue(entry.unsafe)
    }

    /** 边界：大小超过上限标 oversized。 */
    @Test
    fun oversizedAboveLimit() {
        val entry = EntryFactory.parse("big.bin", 500L, Method.DEFLATED, maxSize = 100L)
        assertTrue(entry.oversized)
        assertTrue(entry.reason.isNotEmpty())
    }

    /** 边界：大小恰在上限内不标 oversized。 */
    @Test
    fun withinLimitNotOversized() {
        val entry = EntryFactory.parse("ok.bin", 100L, Method.DEFLATED, maxSize = 100L)
        assertFalse(entry.oversized)
    }

    /** 非法输入：负大小留痕但不按 oversized 计。 */
    @Test
    fun negativeSizeRecordedNotOversized() {
        val entry = EntryFactory.parse("odd.bin", -1L, Method.UNKNOWN)
        assertFalse(entry.oversized)
        assertTrue(entry.reason.contains("负"))
    }

    /** 边界：点号文件名不是独立跳转段，不判 unsafe。 */
    @Test
    fun dottedFileNameIsSafe() {
        val entry = EntryFactory.parse("a..b.epub", 200L, Method.STORED)
        assertFalse(entry.unsafe)
    }

    /** 正常：魔数与后缀一致，命中且无 mismatch。 */
    @Test
    fun magicMatchesSuffix() {
        val entry = EntryFactory.parse("cover.png", 10L, Method.STORED)
        val picked = EntryPicker.pick(entry, pngHeader)
        assertTrue(picked.matched)
        assertFalse(picked.mismatch)
        assertEquals("png", picked.decidedSuffix)
    }

    /** 边界：魔数与后缀冲突标 mismatch，结论仍以魔数为准。 */
    @Test
    fun mismatchFavorsMagic() {
        val entry = EntryFactory.parse("cover.jpg", 10L, Method.STORED)
        val picked = EntryPicker.pick(entry, pngHeader)
        assertTrue(picked.matched)
        assertTrue(picked.mismatch)
        assertEquals("png", picked.decidedSuffix)
    }

    /** 边界：jpeg 别名与 jpg 魔数一致，不误报 mismatch。 */
    @Test
    fun jpegAliasNotMismatch() {
        val entry = EntryFactory.parse("photo.jpeg", 10L, Method.STORED)
        val picked = EntryPicker.pick(entry, jpegHeader)
        assertFalse(picked.mismatch)
        assertEquals("jpg", picked.decidedSuffix)
    }

    /** 非法输入：未登记的文件头不命中魔数，结论退回路径后缀。 */
    @Test
    fun unknownMagicFallsBackToSuffix() {
        val entry = EntryFactory.parse("item.bin", 10L, Method.STORED)
        val picked = EntryPicker.pick(entry, listOf(0x00, 0x01, 0x02))
        assertFalse(picked.matched)
        assertEquals("bin", picked.decidedSuffix)
    }

    /** 非法输入：缺文件头字节时魔数侧不命中。 */
    @Test
    fun nullHeaderDoesNotMatchMagic() {
        val entry = EntryFactory.parse("cover.png", 10L, Method.STORED)
        val picked = EntryPicker.pick(entry, null)
        assertFalse(picked.matched)
        assertEquals("png", picked.suffix)
    }

    /** 正常：末段后缀提取，无后缀返空串。 */
    @Test
    fun suffixExtraction() {
        assertEquals("epub", MagicRegistry.suffixOf("book/shelf.epub"))
        assertEquals("", MagicRegistry.suffixOf("README"))
    }

    /** 正常：批量按路径取头字节核对。 */
    @Test
    fun pickAllByPath() {
        val a = EntryFactory.parse("a.png", 8L, Method.STORED)
        val b = EntryFactory.parse("b.png", 8L, Method.STORED)
        val picked = EntryPicker.pickAll(listOf(a, b), mapOf(a.path to pngHeader, b.path to null))
        assertTrue(picked[0].matched)
        assertFalse(picked[1].matched)
    }

    /** 正常：混合记录后 unsafe / oversized / mismatch 计数对账。 */
    @Test
    fun statsCountMarkers() {
        val recorder = ZipStatsRecorder()
        val unsafeEntry = EntryFactory.parse("../x.txt", 10L, Method.STORED)
        val bigEntry = EntryFactory.parse("big.bin", 500L, Method.DEFLATED, maxSize = 100L)
        val mismatchEntry = EntryFactory.parse("x.jpg", 10L, Method.STORED)
        recorder.record(unsafeEntry)
        recorder.record(bigEntry)
        recorder.record(mismatchEntry, EntryPicker.pick(mismatchEntry, pngHeader))
        val stats = recorder.snapshot()
        assertEquals(3L, stats.entries)
        assertEquals(1L, stats.unsafe)
        assertEquals(1L, stats.oversized)
        assertEquals(1L, stats.mismatch)
    }

    /** 正常：平均条目大小等于大小总和除以条目数。 */
    @Test
    fun statsAverageSize() {
        val recorder = ZipStatsRecorder()
        recorder.record(EntryFactory.parse("a", 20L, Method.STORED))
        recorder.record(EntryFactory.parse("b", 40L, Method.STORED))
        assertEquals(30.0, recorder.snapshot().avgSize, 1e-9)
    }

    /** 边界：空累加器快照各项归零，平均大小不除零。 */
    @Test
    fun emptyStatsIsZero() {
        val stats = ZipStatsRecorder().snapshot()
        assertEquals(0L, stats.entries)
        assertEquals(0.0, stats.avgSize, 1e-9)
        assertEquals(ZipStats.Empty, stats)
    }
}
