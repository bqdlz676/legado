package io.legado.app.help.annot

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 章句注释纯函数模型单测（规格 §8）：偏移映射 / 区间命中 / 多本拼接 / JSON 解析 / 时长常量。
 * 全部喂内存夹具，不碰 Context、不碰引擎实体。
 */
class ChapterAnnotationTest {

    private fun page(index: Int, vararg lines: Pair<Int, Int>) = AnnotationPageSnapshot(
        index = index,
        lines = lines.map { AnnotationLineSnapshot(chapterOffset = it.first, length = it.second) },
    )

    @Test
    fun `offset maps to page and line when inside line range`() {
        val pages = listOf(
            page(0, 0 to 12, 12 to 18),
            page(1, 30 to 20),
        )
        val hit = AnnotationLayout.offsetToPageLine(14, pages)
        assertEquals(AnnotationPageLine(pageIndex = 0, lineIndex = 1, chapterOffset = 12), hit)
        val first = AnnotationLayout.offsetToPageLine(5, pages)
        assertEquals(AnnotationPageLine(0, 0, 0), first)
        val nextPage = AnnotationLayout.offsetToPageLine(35, pages)
        assertEquals(AnnotationPageLine(1, 0, 30), nextPage)
    }

    @Test
    fun `offset outside any line returns null`() {
        val pages = listOf(page(0, 0 to 12, 12 to 18))
        assertNull(AnnotationLayout.offsetToPageLine(30, pages))
        assertNull(AnnotationLayout.offsetToPageLine(-1, pages))
        assertNull(AnnotationLayout.offsetToPageLine(0, emptyList()))
    }

    @Test
    fun `annotation hit uses half open range`() {
        val notes = listOf(
            ChapterAnnotation(0, 120, "惠公注", "杜预注"),
            ChapterAnnotation(120, 280, "寤生注", "孔颖达疏"),
        )
        assertEquals("惠公注", AnnotationLayout.annotationAt(0, notes)?.text)
        assertEquals("惠公注", AnnotationLayout.annotationAt(119, notes)?.text)
        assertEquals("寤生注", AnnotationLayout.annotationAt(120, notes)?.text)
        assertNull(AnnotationLayout.annotationAt(280, notes))
        assertNull(AnnotationLayout.annotationAt(-1, notes))
    }

    @Test
    fun `annotations at offset keeps every matching edition`() {
        val notes = listOf(
            ChapterAnnotation(0, 120, "杜说", "杜预注"),
            ChapterAnnotation(0, 120, "孔说", "孔颖达疏"),
            ChapterAnnotation(120, 280, "后段", "杨伯峻注"),
        )
        val hit = AnnotationLayout.annotationsAt(40, notes)
        assertEquals(2, hit.size)
        assertTrue(hit.any { it.edition == "杜预注" })
        assertTrue(hit.any { it.edition == "孔颖达疏" })
        assertTrue(AnnotationLayout.annotationsAt(200, notes).single().edition == "杨伯峻注")
    }

    @Test
    fun `combine editions joins picked notes with edition brackets`() {
        val notes = listOf(
            ChapterAnnotation(0, 120, "惠公，鲁惠公。", "杜预注"),
            ChapterAnnotation(0, 120, "元妃，嫡夫人也。", "孔颖达疏"),
        )
        val combined = AnnotationLayout.combineEditions(notes, setOf("杜预注", "孔颖达疏"))
        assertEquals("【杜预注】惠公，鲁惠公。\n【孔颖达疏】元妃，嫡夫人也。", combined)
    }

    @Test
    fun `combine editions filters unpicked and drops empty`() {
        val notes = listOf(
            ChapterAnnotation(0, 120, "杜说", "杜预注"),
            ChapterAnnotation(0, 120, "孔说", "孔颖达疏"),
        )
        val picked = AnnotationLayout.combineEditions(notes, setOf("杜预注"))
        assertEquals("【杜预注】杜说", picked)
        assertEquals("", AnnotationLayout.combineEditions(notes, emptySet()))
        assertEquals("", AnnotationLayout.combineEditions(emptyList(), setOf("杜预注")))
        assertEquals("", AnnotationLayout.combineEditions(notes, setOf("杨伯峻注")))
    }

    @Test
    fun `available editions distinct preserve order`() {
        val notes = listOf(
            ChapterAnnotation(0, 10, "a", "杜预注"),
            ChapterAnnotation(10, 20, "b", "杜预注"),
            ChapterAnnotation(20, 30, "c", "孔颖达疏"),
        )
        assertEquals(listOf("杜预注", "孔颖达疏"), AnnotationLayout.availableEditions(notes))
    }

    @Test
    fun `codec parses chapter entries and strips edition prefix`() {
        val json = """
            {
              "隐公元年": [
                { "range": [0, 120], "edition": "杜预注", "text": "惠公，鲁惠公。" },
                { "range": [120, 280], "text": "【孔颖达疏】言寤生而惊姜氏。" },
                { "range": [280, 360], "text": "杨伯峻注：故名曰寤生。" }
              ]
            }
        """.trimIndent()
        val notes = AnnotationJsonCodec.parse(json, "隐公元年")
        assertEquals(3, notes.size)
        assertEquals("杜预注", notes[0].edition)
        assertEquals("惠公，鲁惠公。", notes[0].text)
        assertEquals("孔颖达疏", notes[1].edition)
        assertEquals("言寤生而惊姜氏。", notes[1].text)
        assertEquals("杨伯峻注", notes[2].edition)
        assertEquals("故名曰寤生。", notes[2].text)
    }

    @Test
    fun `codec returns empty on missing chapter bad json or blank`() {
        val json = """{ "隐公元年": [ { "range": [0, 10], "text": "x" } ] }"""
        assertTrue(AnnotationJsonCodec.parse(json, "桓公二年").isEmpty())
        assertTrue(AnnotationJsonCodec.parse(null, "隐公元年").isEmpty())
        assertTrue(AnnotationJsonCodec.parse("", "隐公元年").isEmpty())
        assertTrue(AnnotationJsonCodec.parse("{ not json", "隐公元年").isEmpty())
    }

    @Test
    fun `codec drops entry without valid range`() {
        val json = """
            { "隐公元年": [
              { "range": [120, 10], "text": "倒序区间" },
              { "range": [0], "text": "单端点" },
              { "text": "无区间" },
              { "range": [0, 8], "text": "保留" }
            ] }
        """.trimIndent()
        val notes = AnnotationJsonCodec.parse(json, "隐公元年")
        assertEquals(1, notes.size)
        assertEquals("保留", notes.single().text)
    }

    @Test
    fun `fade constant is spec two hundred millis`() {
        // 规格 §8：注释条偏移轮替淡出 / 淡入各 200ms；单源常量，UI 与本测试同取。
        assertEquals(200, ANNOTATION_BAR_FADE_MS)
    }

    @Test
    fun `edition normalizes blank to generic label`() {
        assertEquals("注", AnnotationEdition.normalize(null))
        assertEquals("注", AnnotationEdition.normalize("  "))
        assertEquals("杜预注", AnnotationEdition.normalize("杜预注"))
        assertEquals(listOf("杜预注", "孔颖达疏", "杨伯峻注"), AnnotationEdition.knownLabels)
    }
}
