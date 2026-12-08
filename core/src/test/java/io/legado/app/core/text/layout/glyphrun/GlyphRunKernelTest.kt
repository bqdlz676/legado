package io.legado.app.core.text.layout.glyphrun

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.roundToInt

/**
 * 字形指令流内核单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单 ①–⑪：字数守恒、空行不产指令、取整偏差可复算、行高算式、预留重叠合并、
 * 座标越界带序号、预留超界检出、按 kind 计数、全合法 ok、指令流不可变、统计与输入一致；
 * 另附宽度不等长抛错、不重叠预留原样保留、预留区间越出行长三例边界。
 *
 * 断言回源生产件 KDoc 口径：改坏哪条规则对应用例会红。
 */
class GlyphRunKernelTest {

    private fun build(
        text: String,
        widths: List<Float>,
        fontSize: Float = 16f,
        baselineY: Int = 0,
        overrides: Map<Int, GlyphKind> = emptyMap(),
    ): RunBuilder.BuiltLine = RunBuilder.build(
        RunBuilder.LineInput(
            text = text,
            widths = widths,
            fontSize = fontSize,
            baselineY = baselineY,
            kindOverrides = overrides,
        ),
    )

    private fun validContext(
        text: String,
        runs: GlyphRunList,
        reserves: List<ReserveBox> = emptyList(),
        lineTop: Int = 20,
    ): RunValidator.Context = RunValidator.Context(
        text = text,
        runs = runs,
        pageWidth = 300,
        pageHeight = 400,
        lineTop = lineTop,
        reserves = reserves,
        fontSize = 16f,
        lineGap = 6f,
    )

    /** ① 指令数与原文字数守恒，逐字字符一致。 */
    @Test
    fun `run count and chars match source text`() {
        val text = "甲乙丙"
        val built = build(text, listOf(10f, 10f, 10f))
        assertEquals(text.length, built.runs.size)
        repeat(text.length) { i ->
            assertEquals(text[i], built.runs[i].char)
            assertEquals(i, built.runs[i].ordinal)
        }
    }

    /** ② 空行不产指令，偏差账为零。 */
    @Test
    fun `empty line emits no instructions`() {
        val built = build("", emptyList())
        assertTrue(built.runs.isEmpty)
        assertEquals(0, built.runs.size)
        assertEquals(0f, built.roundingDeviation, 1e-6f)
        assertTrue(built.perCharDeviation.isEmpty())
    }

    /** ③ 座标取整且偏差累计可独立复算。 */
    @Test
    fun `rounded coordinates and deviation are recomputable`() {
        val widths = listOf(10.3f, 9.7f, 10.6f)
        val built = build("甲乙丙", widths)

        var raw = 0f
        val expectedX = ArrayList<Int>()
        val expectedDev = ArrayList<Float>()
        var expectedSum = 0f
        for (width in widths) {
            val rounded = raw.roundToInt()
            expectedX += rounded
            val deviation = rounded - raw
            expectedDev += deviation
            expectedSum += deviation
            raw += width
        }

        assertEquals(expectedX, built.runs.entries().map { it.x })
        assertEquals(expectedDev, built.perCharDeviation)
        assertEquals(expectedSum, built.roundingDeviation, 1e-6f)
    }

    /** ④ 行高 = 字高 + 行距 + 上槽预留 + 下槽预留。 */
    @Test
    fun `line height is glyph plus gap plus top and bottom reserve`() {
        val reserves = listOf(
            ReserveBox(ReserveKind.TOP_MARK, 0, 2, thickness = 3f),
            ReserveBox(ReserveKind.RUBY, 1, 3, thickness = 8f),
            ReserveBox(ReserveKind.BOTTOM_MARK, 0, 2, thickness = 4f),
        )
        val height = ReserveBox.lineHeightOf(fontSize = 16f, lineGap = 6f, reserves = reserves)
        assertEquals(16f + 6f + 8f + 4f, height, 1e-6f)
    }

    /** ⑤ 同槽重叠预留合并为一块，区间并集、厚度取大、kind 取优先级，标 merged。 */
    @Test
    fun `overlapping reserves merge and carry merged flag`() {
        val a = ReserveBox(ReserveKind.TOP_MARK, 0, 3, thickness = 3f)
        val b = ReserveBox(ReserveKind.RUBY, 2, 5, thickness = 8f)
        val merged = ReserveBox.merge(listOf(a, b))

        assertEquals(1, merged.size)
        val box = merged.single()
        assertTrue(box.merged)
        assertEquals(0, box.start)
        assertEquals(5, box.endExclusive)
        assertEquals(8f, box.thickness, 1e-6f)
        assertEquals(ReserveKind.RUBY, box.kind)
    }

    /** ⑥ 横座标出页被检出，问题带回越界字符序号。 */
    @Test
    fun `out of page x is reported with ordinal`() {
        val runs = GlyphRunList.of(
            listOf(
                GlyphRun(0, '甲', 0, 0, 16f, GlyphKind.BODY),
                GlyphRun(1, '乙', 120, 0, 16f, GlyphKind.BODY),
            ),
        )
        val result = RunValidator.validate(
            RunValidator.Context(
                text = "甲乙",
                runs = runs,
                pageWidth = 100,
                pageHeight = 200,
                lineTop = 20,
            ),
        )
        assertFalse(result.ok)
        val issue = result.issues.single { it.kind == IssueKind.X_OUT_OF_PAGE }
        assertEquals(1, issue.ordinal)
    }

    /** ⑦ 上槽预留超出行上空间被检出。 */
    @Test
    fun `reserve overflow above line is reported`() {
        val runs = GlyphRunList.of(
            listOf(GlyphRun(0, '甲', 0, 0, 16f, GlyphKind.BODY)),
        )
        val reserve = ReserveBox(ReserveKind.RUBY, 0, 1, thickness = 30f)
        val result = RunValidator.validate(
            validContext(text = "甲", runs = runs, reserves = listOf(reserve), lineTop = 10),
        )
        assertFalse(result.ok)
        assertTrue(result.issues.any { it.kind == IssueKind.RESERVE_TOP_OVERFLOW })
    }

    /** ⑧ 按 kind 计数正确：默认形态分类 + 覆盖档各归各桶。 */
    @Test
    fun `kind recount matches independent classification`() {
        val built = build("甲 乙，", listOf(10f, 5f, 10f, 10f))
        val counts = built.runs.countByKind()
        assertEquals(2, counts[GlyphKind.BODY])
        assertEquals(1, counts[GlyphKind.SPACE])
        assertEquals(1, counts[GlyphKind.PUNCT])
        assertEquals(0, counts[GlyphKind.NOTE])
        assertEquals(0, counts[GlyphKind.PLACEHOLDER])

        val overridden = build(
            "甲乙，",
            listOf(10f, 10f, 10f),
            overrides = mapOf(0 to GlyphKind.NOTE, 2 to GlyphKind.PLACEHOLDER),
        )
        val overrideCounts = overridden.runs.countByKind()
        assertEquals(1, overrideCounts[GlyphKind.NOTE])
        assertEquals(1, overrideCounts[GlyphKind.PLACEHOLDER])
        assertEquals(1, overrideCounts[GlyphKind.BODY])
    }

    /** ⑨ 全合法输入：ok 为真，问题清单为空。 */
    @Test
    fun `fully valid input reports ok with empty issues`() {
        val built = build("甲乙丙", listOf(10f, 10f, 10f))
        val result = RunValidator.validate(validContext(text = "甲乙丙", runs = built.runs))
        assertTrue(result.ok)
        assertTrue(result.issues.isEmpty())
    }

    /** ⑩ 指令流不可变：改装配源列表不影响已装配流；快照副本改动也不回流。 */
    @Test
    fun `instruction stream stays immutable after source list mutation`() {
        val source = mutableListOf(
            GlyphRun(0, '甲', 0, 0, 16f, GlyphKind.BODY),
            GlyphRun(1, '乙', 10, 0, 16f, GlyphKind.BODY),
        )
        val list = GlyphRunList.of(source)

        source.clear()
        assertEquals(2, list.size)

        val mutableSnapshot = list.entries().toMutableList()
        mutableSnapshot.clear()
        assertEquals(2, list.size)
        assertEquals('甲', list[0].char)
    }

    /** ⑪ 统计与输入一致：计数、占比、平均偏差、问题数逐项独立复算相等。 */
    @Test
    fun `stats agree with independent recount of inputs`() {
        val text = "甲乙丙"
        val built = build(text, listOf(10.3f, 9.7f, 10.6f))
        val validation = RunValidator.validate(validContext(text = text, runs = built.runs))
        val stats = RunStats.of(built.runs, built.roundingDeviation, validation)

        assertEquals(built.runs.size, stats.runCount)
        assertEquals(built.runs.countByKind(), stats.countsByKind)

        val bodyCount = built.runs.countOf(GlyphKind.BODY)
        val bodyRatio = assertNotNull(stats.ratioByKind[GlyphKind.BODY])
        assertEquals(bodyCount.toFloat() / built.runs.size, bodyRatio, 1e-6f)
        assertEquals(
            built.roundingDeviation / built.runs.size,
            stats.averageRoundingDeviation,
            1e-6f,
        )
        assertEquals(validation.issues.size, stats.issueCount)
        assertTrue(validation.ok)
    }

    /** 附：宽度数与字数不等长属契约断裂，装配点抛错，不静默补零截断。 */
    @Test(expected = IllegalArgumentException::class)
    fun `width list length mismatch throws`() {
        build("甲乙", listOf(10f))
    }

    /** 附：不重叠的两块下槽预留原样保留，不标 merged。 */
    @Test
    fun `disjoint reserves stay separate unmerged`() {
        val a = ReserveBox(ReserveKind.BOTTOM_MARK, 0, 1, thickness = 2f)
        val b = ReserveBox(ReserveKind.BOTTOM_MARK, 3, 4, thickness = 2f)
        val merged = ReserveBox.merge(listOf(a, b))
        assertEquals(2, merged.size)
        assertTrue(merged.all { !it.merged })
    }

    /** 附：预留区间越出行长被检出。 */
    @Test
    fun `reserve span outside text length is reported`() {
        val runs = GlyphRunList.of(
            listOf(GlyphRun(0, '甲', 0, 0, 16f, GlyphKind.BODY)),
        )
        val bad = ReserveBox(ReserveKind.TOP_MARK, 0, 3, thickness = 2f)
        val result = RunValidator.validate(
            validContext(text = "甲", runs = runs, reserves = listOf(bad)),
        )
        assertTrue(result.issues.any { it.kind == IssueKind.RESERVE_SPAN_INVALID })
    }
}
