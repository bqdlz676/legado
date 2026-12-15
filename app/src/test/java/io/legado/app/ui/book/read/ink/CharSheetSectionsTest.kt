package io.legado.app.ui.book.read.ink

import io.legado.app.help.dict.CharEntry
import io.legado.app.ui.book.read.page.ReaderDetailKind
import io.legado.app.ui.book.read.page.ReaderDetailRequest
import io.legado.app.ui.components.HalfSheetFallback
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 字词 Sheet 四段装配纯函数 JVM 单测（纯 JVM，不触 Android / ReadBook / 协程）。
 *
 * 被测：[buildCharSheetSections]（CharSheetSections.kt）；桩 resolver 覆盖字目 / 说文 /
 * 反切 / 用例 / 词表五路出口，不直连字典单例。
 *
 * 断言口径逐字对齐规格切片-11 §5.3：段序 PRONUNCIATION → SHUOWEN → QUOTATIONS → WORDS；
 * 古籍用例硬截断 3 条；常见词硬截断 14 个；空段落对应兜底文案。
 */
class CharSheetSectionsTest {

    /** 桩 resolver：五路出口全部由用例注入。 */
    private open class StubResolver(
        var entry: CharEntry? = null,
        var shuowen: String? = null,
        var fanqie: String? = null,
        var usage: List<String> = emptyList(),
        var words: List<String> = emptyList(),
    ) : CharSheetResolver {

        override fun entryOf(token: String): CharEntry? = entry

        override fun shuowenOf(token: String): String? = shuowen

        override fun fanqieOf(token: String): String? = fanqie

        override fun usageOf(token: String): List<String> = usage

        override fun prefixWords(prefix: String, limit: Int): List<String> =
            words.take(limit)
    }

    private fun entry(
        char: String = "天",
        pinyin: String? = "tian",
        radical: String? = "大",
        strokes: Int? = 4,
        senses: List<String> = listOf("天空", "凡所称至尊"),
    ): CharEntry = CharEntry(
        char = char,
        pinyin = pinyin,
        radical = radical,
        strokes = strokes,
        senses = senses,
        source = "本地字库",
    )

    private fun req(token: String, detail: String = ""): ReaderDetailRequest =
        ReaderDetailRequest(
            kind = ReaderDetailKind.CHAR,
            token = token,
            detail = detail,
        )

    @Test
    fun `四段齐全 段序严格为 PRONUNCIATION SHUOWEN QUOTATIONS WORDS`() {
        val usage = listOf("《论语》「唯天为大」", "《诗经》「日之夕矣」", "《周易》「天行健」", "《楚辞》「悲秋风」")
        val words = (1..16).map { "天$it" }
        val resolver = StubResolver(
            entry = entry(),
            shuowen = "颠也。至高无上，从一大。",
            fanqie = "他前切",
            usage = usage,
            words = words,
        )

        val sections = buildCharSheetSections(req("天"), resolver)

        assertEquals(4, sections.size)
        assertEquals(
            listOf(
                CharSectionKind.PRONUNCIATION,
                CharSectionKind.SHUOWEN,
                CharSectionKind.QUOTATIONS,
                CharSectionKind.WORDS,
            ),
            sections.map { it.kind },
        )

        // ① 拼音 · 部首 · 笔画 合成首行，义项逐行列全。
        val pronunciation = sections[0]
        assertEquals("拼音 tian · 部首 大 · 4画", pronunciation.lines.first())
        assertEquals(listOf("天空", "凡所称至尊"), pronunciation.lines.drop(1))

        // ② 说文释文与反切各占一行。
        assertEquals(listOf("说文：颠也。至高无上，从一大。", "反切：他前切"), sections[1].lines)

        // ③ 古籍用例硬截断 3 条（规格上限）。
        assertEquals(3, sections[2].lines.size)
        assertEquals(usage.take(3), sections[2].lines)

        // ④ 常见词硬截断 14 个（规格上限）。
        assertEquals(14, sections[3].lines.size)
    }

    @Test
    fun `字库全空 四段各落兜底文案 不留空白态`() {
        val resolver = StubResolver()

        val sections = buildCharSheetSections(req("龘"), resolver)

        assertEquals(4, sections.size)
        assertEquals(listOf(HalfSheetFallback.MISSING_TEXT), sections[0].lines)
        assertEquals(listOf(HalfSheetFallback.MISSING_TEXT), sections[1].lines)
        assertEquals(listOf(HalfSheetFallback.QUOTATION_EMPTY_GUIDE), sections[2].lines)
        assertEquals(listOf(HalfSheetFallback.WORDS_EMPTY_GUIDE), sections[3].lines)
    }

    @Test
    fun `字库未收 采集 detail 散行归入义项段 不丢原文`() {
        val resolver = StubResolver(entry = null)

        val sections = buildCharSheetSections(
            req("抽", detail = "引出、拔出。\n取出；提取。"),
            resolver,
        )

        val pronunciation = sections.first { it.kind == CharSectionKind.PRONUNCIATION }
        assertEquals(listOf("引出、拔出。", "取出；提取。"), pronunciation.lines)
    }

    @Test
    fun `义项空缺 拼音部首笔画仍上屏 其余段兜底`() {
        val resolver = StubResolver(
            entry = entry(senses = emptyList()),
            shuowen = null,
            usage = emptyList(),
            words = emptyList(),
        )

        val sections = buildCharSheetSections(req("天"), resolver)

        val pronunciation = sections.first { it.kind == CharSectionKind.PRONUNCIATION }
        assertEquals(listOf("拼音 tian · 部首 大 · 4画"), pronunciation.lines)
        assertEquals(listOf(HalfSheetFallback.MISSING_TEXT), sections[1].lines)
        assertEquals(listOf(HalfSheetFallback.QUOTATION_EMPTY_GUIDE), sections[2].lines)
        assertEquals(listOf(HalfSheetFallback.WORDS_EMPTY_GUIDE), sections[3].lines)
    }

    @Test
    fun `反切无源时说文仍上屏 不凑反切行`() {
        val resolver = StubResolver(
            entry = entry(),
            shuowen = "颠也。",
            fanqie = null,
        )

        val sections = buildCharSheetSections(req("天"), resolver)
        assertEquals(listOf("说文：颠也。"), sections[1].lines)
    }

    @Test
    fun `常见词按词目逐行列出`() {
        val resolver = StubResolver(
            entry = entry(),
            words = listOf("天子", "天下"),
        )

        val sections = buildCharSheetSections(req("天"), resolver)
        val words = sections.first { it.kind == CharSectionKind.WORDS }
        assertTrue(words.lines.contains("天子"))
        assertTrue(words.lines.contains("天下"))
    }
}
