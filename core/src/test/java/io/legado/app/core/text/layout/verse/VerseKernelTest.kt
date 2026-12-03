package io.legado.app.core.text.layout.verse

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 韵文排版内核单测：体裁粗判、题居中、诗两句一行、词片间空行、句读折行、
 * 片不跨页与超页高降级、统计一致。纯 JVM 夹具，不读资产、不联网、不依赖既有包。
 */
class VerseKernelTest {

    private val classifier = VerseClassifier()

    /** ① 四言成对：四句四言、相邻等长，判诗。 */
    @Test
    fun `four character paired lines classify as poem`() {
        val verse = classifier.classify(
            listOf("关关雎鸠", "在河之洲", "窈窕淑女", "君子好逑")
        )
        assertEquals(VerseKind.POEM, verse.kind)
        assertFalse(verse.fallbackToPlain)
    }

    /** ② 七言：四句七言、句长一致，判诗。 */
    @Test
    fun `seven character lines classify as poem`() {
        val verse = classifier.classify(
            listOf(
                "两个黄鹂鸣翠柳，", "一行白鹭上青天。",
                "窗含西岭千秋雪，", "门泊东吴万里船。",
            )
        )
        assertEquals(VerseKind.POEM, verse.kind)
    }

    /** ③ 长短句交错：片间空行 + 句读标点 + 句长参差，判词。 */
    @Test
    fun `varying length clauses with stanza break classify as ci`() {
        val verse = classifier.classify(
            listOf(
                "大江东去，", "浪淘尽，", "千古风流人物。",
                "",
                "故垒西边，", "人道是，", "三国周郎赤壁。",
            )
        )
        assertEquals(VerseKind.CI, verse.kind)
        assertEquals(2, verse.stanzaCount)
    }

    /** ④ 对偶长句：相邻两句严格等长、长句为主，判骈。 */
    @Test
    fun `parallel long couplets classify as pian`() {
        val verse = classifier.classify(
            listOf(
                "落霞与孤鹜齐飞，", "秋水共长天一色。",
                "老当益壮宁移白首之心，", "穷且益坚不坠青云之志。",
            )
        )
        assertEquals(VerseKind.PIAN, verse.kind)
    }

    /** ⑤ 全无特征：散句长段、无齐言无对偶，判未知并回落普通正文。 */
    @Test
    fun `plain prose falls back to unknown`() {
        val verse = classifier.classify(
            listOf(
                "话说这一日清晨主人公便收拾行囊出了门沿街走了半里地。",
                "只见前方一座茶楼挑着酒旗他便掀帘进去拣了个临窗座位坐下。",
            )
        )
        assertEquals(VerseKind.UNKNOWN, verse.kind)
        assertTrue(verse.fallbackToPlain)
    }

    /** ⑥ 题居中：左空 =（版心宽 − 题宽）/2；题宽 = 题字数 × 单字估宽。 */
    @Test
    fun `title centered with half remainder indent`() {
        val verse = Verse(
            VerseKind.POEM,
            "春望",
            listOf(VerseStanza(listOf("国破山河在", "城春草木深"))),
        )
        val spec = VerseSpec(availableWidth = 100, charWidth = 10)
        val result = VerseLayout().layout(verse, spec)
        val title = result.lines.first { it.role == VerseRole.TITLE }
        assertEquals(40, title.x)
    }

    /** ⑦ 诗两句一行：两句合一行放得下时并为一条落位行。 */
    @Test
    fun `poem pairs two lines into one row`() {
        val verse = Verse(
            VerseKind.POEM,
            null,
            listOf(VerseStanza(listOf("床前明月光", "疑是地上霜"))),
        )
        val spec = VerseSpec(availableWidth = 120, charWidth = 10)
        val result = VerseLayout().layout(verse, spec)
        val body = result.lines.filter { it.role == VerseRole.BODY }
        assertEquals(1, body.size)
        assertEquals("床前明月光　疑是地上霜", body.first().text)
    }

    /** ⑧ 词片间空一行：相邻片首行与上片末行的纵向气口等于一个片间空行高。 */
    @Test
    fun `ci leaves one blank line between stanzas`() {
        val verse = Verse(
            VerseKind.CI,
            null,
            listOf(
                VerseStanza(listOf("大江东去，", "浪淘尽，")),
                VerseStanza(listOf("故垒西边，", "人道是，")),
            ),
        )
        val spec = VerseSpec(availableWidth = 100, lineHeight = 20, stanzaGap = 20)
        val result = VerseLayout().layout(verse, spec)
        val body = result.lines.filter { it.role == VerseRole.BODY }
        val lastOfFirst = body[1]
        val firstOfSecond = body[2]
        assertEquals(
            spec.stanzaGap,
            firstOfSecond.y - lastOfFirst.y - spec.lineHeight,
        )
    }

    /** ⑨ 单行超宽在句读处折：首段落在逗号之后，次段承接下一句，不在实字中间硬切。 */
    @Test
    fun `overlong line wraps at clause punctuation not hard cut`() {
        val verse = Verse(
            VerseKind.PIAN,
            null,
            listOf(VerseStanza(listOf("花间一壶酒，独酌无相亲。"))),
        )
        val spec = VerseSpec(availableWidth = 60, charWidth = 10)
        val result = VerseLayout().layout(verse, spec)
        val body = result.lines.filter { it.role == VerseRole.BODY }
        assertEquals(2, body.size)
        assertTrue(body[0].text.endsWith("，"))
        assertEquals("独酌无相亲。", body[1].text)
        assertTrue(body[1].wrapped)
    }

    /** ⑩ 片不跨页：整片放不下当前页余量即整片下推，两片各占一页、无跨页标记。 */
    @Test
    fun `stanza never split and whole pushed to next page`() {
        val verse = Verse(
            VerseKind.CI,
            null,
            listOf(
                VerseStanza(listOf("片一甲句，", "片一乙句，")),
                VerseStanza(listOf("片二甲句，", "片二乙句，")),
            ),
        )
        val spec = VerseSpec(availableWidth = 100, lineHeight = 20)
        val layout = VerseLayout().layout(verse, spec)
        val result = VersePager().paginate(layout, pageHeight = 60)
        assertEquals(2, result.pageCount)
        assertEquals(2, result.pages[0].lines.size)
        assertEquals(2, result.pages[1].lines.size)
        assertTrue(result.pages.flatMap { it.splitStanzas }.isEmpty())
        assertFalse(layout.verse.stanzas.any { it.stanzaSplit })
    }

    /** ⑪ 片超页高：降级允许跨页拆分，并在片上标 stanzaSplit、页上记拆分片序号。 */
    @Test
    fun `oversize stanza degrades to split and flagged`() {
        val verse = Verse(
            VerseKind.CI,
            null,
            listOf(VerseStanza(List(5) { "长句第${it}句，" })),
        )
        val spec = VerseSpec(availableWidth = 100, lineHeight = 20)
        val layout = VerseLayout().layout(verse, spec)
        val result = VersePager().paginate(layout, pageHeight = 40)
        assertTrue(result.pageCount >= 2)
        assertTrue(layout.verse.stanzas.first().stanzaSplit)
        assertTrue(result.pages.any { it.splitStanzas.contains(0) })
    }

    /** ⑫ 统计与输入一致：体裁计数、片数、最长句字数、回落条数与手数一致。 */
    @Test
    fun `stats match input verses`() {
        val poem = Verse(
            VerseKind.POEM,
            "静夜思",
            listOf(VerseStanza(listOf("床前明月光，", "疑是地上霜。"))),
        )
        val unknown = Verse.plainFallback(
            null,
            listOf(VerseStanza(listOf("一段散文。"))),
        )
        val stats = VerseStats.ofMany(listOf(poem, unknown))
        assertEquals(1, stats.kindCounts.getValue(VerseKind.POEM))
        assertEquals(1, stats.kindCounts.getValue(VerseKind.UNKNOWN))
        assertEquals(2, stats.stanzaCount)
        assertEquals(5, stats.longestLineChars)
        assertEquals(1, stats.fallbackPlainCount)
        assertEquals(0, stats.stanzaSplitCount)
    }

    /** 补充 ⑬ 空输入不抛：直出未知兜底，统计全零。 */
    @Test
    fun `empty input falls back without throwing`() {
        val verse = classifier.classify(emptyList())
        assertEquals(VerseKind.UNKNOWN, verse.kind)
        assertTrue(verse.fallbackToPlain)
        val stats = VerseStats.of(verse)
        assertEquals(0, stats.stanzaCount)
        assertEquals(0, stats.longestLineChars)
    }

    /** 补充 ⑭ 分页空排版直出零页；空统计映射为空。 */
    @Test
    fun `empty layout yields zero pages and empty stats`() {
        val empty = Verse.plainFallback(null, emptyList())
        val layout = VerseLayout().layout(empty, VerseSpec(availableWidth = 100))
        val result = VersePager().paginate(layout, pageHeight = 100)
        assertEquals(0, result.pageCount)
        assertEquals(0, VerseStats.Empty.stanzaCount)
        assertEquals(0, VerseStats.Empty.longestLineChars)
        assertTrue(VerseStats.Empty.kindCounts.isEmpty())
    }
}
