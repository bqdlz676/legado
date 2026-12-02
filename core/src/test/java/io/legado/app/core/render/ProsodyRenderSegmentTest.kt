package io.legado.app.core.render

import io.legado.app.core.compute.CoupletPair
import io.legado.app.core.compute.ProsoLevel
import io.legado.app.core.compute.ProsoMark
import io.legado.app.core.compute.ProsoSource
import io.legado.app.core.compute.RhymeFinal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 句读停顿渲染分段内核单测：主路径（单句一段 / 三档停顿 / 缩进 / 墨色 / 横竖排 / 对仗 /
 * 韵脚 / 节拍 / 确定性）+ 边界（断句点空 / 非单调 / 下标越界 / 未登记档位 / 超上限粗化 /
 * 纯空白）。单测只写不跑，留 B 段云端 CI 执行。
 */
class ProsodyRenderSegmentTest {

    /** 构造既有标点断点；锚点字缺省为 null（节奏补顿同形），层级由入参指定。 */
    private fun mark(index: Int, level: ProsoLevel): ProsoMark =
        ProsoMark(index, level, ProsoSource.EXISTING_PUNCTUATION, null)

    /** 取 Segmented 分支分段序列；其余分支直接断言失败用例不进本 helper。 */
    private fun segmented(result: ProsodySegmentResult): List<RenderSegment> =
        (result as ProsodySegmentResult.Segmented).segments

    /** 取拒入分支原因；类型不符时强转即失败，等价类型断言。 */
    private fun unsupported(result: ProsodySegmentResult): UnsupportedReason =
        (result as ProsodySegmentResult.Unsupported).reason

    /** 取数据不足分支原因；类型不符时强转即失败，等价类型断言。 */
    private fun insufficient(result: ProsodySegmentResult): ProsodySegmentInsufficientReason =
        (result as ProsodySegmentResult.InsufficientData).reason

    /** 三档夹具：桃、李，松竹。下标 0桃 1、 2李 3， 4松 5竹 6。 */
    private val threeTierText = "桃、李，松竹。"
    private val threeTierMarks = listOf(
        mark(1, ProsoLevel.PAUSE),
        mark(3, ProsoLevel.READ),
        mark(6, ProsoLevel.SENTENCE),
    )

    @Test
    fun `single clause closes into one segment`() {
        val segments = segmented(
            ProsodyRenderSegment.segment("山水。", listOf(mark(2, ProsoLevel.SENTENCE))),
        )
        assertEquals(1, segments.size)
        assertEquals(0, segments.first().start)
        assertEquals(3, segments.first().endExclusive)
        assertEquals(ProsoLevel.SENTENCE, segments.first().pause)
    }

    @Test
    fun `pause widths grow from pause to read to sentence`() {
        val byLevel = segmented(ProsodyRenderSegment.segment(threeTierText, threeTierMarks))
            .associateBy { it.pause }
        // 顿＜读＜句：三档停顿宽度严格递增，反序即失败。
        assertTrue(byLevel.getValue(ProsoLevel.PAUSE).pauseWidth <
            byLevel.getValue(ProsoLevel.READ).pauseWidth)
        assertTrue(byLevel.getValue(ProsoLevel.READ).pauseWidth <
            byLevel.getValue(ProsoLevel.SENTENCE).pauseWidth)
    }

    @Test
    fun `sentence segment carries indent, lower tiers do not`() {
        val byLevel = segmented(ProsodyRenderSegment.segment(threeTierText, threeTierMarks))
            .associateBy { it.pause }
        assertEquals(0, byLevel.getValue(ProsoLevel.PAUSE).indentUnits)
        assertEquals(0, byLevel.getValue(ProsoLevel.READ).indentUnits)
        assertTrue(byLevel.getValue(ProsoLevel.SENTENCE).indentUnits > 0)
    }

    @Test
    fun `tail ink density sentence above read above pause`() {
        val byLevel = segmented(ProsodyRenderSegment.segment(threeTierText, threeTierMarks))
            .associateBy { it.pause }
        // 句末收笔最浓，读级居中，顿歇最轻；浓度均落在 (0,1] 内。
        assertTrue(byLevel.getValue(ProsoLevel.PAUSE).tailInkDensity <
            byLevel.getValue(ProsoLevel.READ).tailInkDensity)
        assertTrue(byLevel.getValue(ProsoLevel.READ).tailInkDensity <
            byLevel.getValue(ProsoLevel.SENTENCE).tailInkDensity)
        assertTrue(byLevel.values.all { it.tailInkDensity > 0.0 && it.tailInkDensity <= 1.0 })
    }

    @Test
    fun `horizontal layout groups segments by row unit`() {
        val config = ProsodySegmentConfig.Default.copy(charsPerFlowUnit = 3)
        val segments = segmented(
            ProsodyRenderSegment.segment(
                text = threeTierText, marks = threeTierMarks,
                layout = SegmentLayout.HORIZONTAL, config = config,
            )
        )
        // 段长 2 / 2 / 3：前两段同处首行，第三段累计超 3 字进次行。
        assertEquals(SegmentLayout.HORIZONTAL, segments.first().layout)
        assertEquals(0, segments[0].flowOrdinal)
        assertEquals(0, segments[1].flowOrdinal)
        assertEquals(1, segments[2].flowOrdinal)
    }

    @Test
    fun `vertical layout assigns column ordinals`() {
        val config = ProsodySegmentConfig.Default.copy(charsPerFlowUnit = 3)
        val segments = segmented(
            ProsodyRenderSegment.segment(
                text = threeTierText, marks = threeTierMarks,
                layout = SegmentLayout.VERTICAL, config = config,
            )
        )
        // 竖排口径同出分段序列，flowOrdinal 语义转为列号；前两段首列、第三段次列。
        assertEquals(SegmentLayout.VERTICAL, segments.first().layout)
        assertEquals(0, segments[0].flowOrdinal)
        assertEquals(0, segments[1].flowOrdinal)
        assertEquals(1, segments[2].flowOrdinal)
    }

    @Test
    fun `couplet pair splits into upper and lower groups`() {
        val text = "天高云淡，地阔天长。"
        val marks = listOf(mark(4, ProsoLevel.READ), mark(9, ProsoLevel.SENTENCE))
        val pairs = listOf(CoupletPair(0, 4, 5, 9, clauseLength = 4))
        val segments = segmented(ProsodyRenderSegment.segment(text, marks, pairs = pairs))
        assertEquals(2, segments.size)
        assertEquals(CoupletSide.UPPER, segments[0].coupletSide)
        assertEquals(CoupletSide.LOWER, segments[1].coupletSide)
        assertEquals(segments[0].coupletGroup, segments[1].coupletGroup)
        assertTrue(segments[0].coupletGroup >= 0)
    }

    @Test
    fun `rhyme final index marked on the segment that holds it`() {
        val text = "天高云淡，地阔天长。"
        val marks = listOf(mark(4, ProsoLevel.READ), mark(9, ProsoLevel.SENTENCE))
        val rhymeFinals = listOf(RhymeFinal("长".first(), index = 8))
        val segments = segmented(
            ProsodyRenderSegment.segment(text, marks, rhymeFinals = rhymeFinals),
        )
        assertNull(segments[0].rhymeFinalIndex)
        assertEquals(8, segments[1].rhymeFinalIndex)
    }

    @Test
    fun `empty marks rejected as insufficient data`() {
        val result = ProsodyRenderSegment.segment(text = "山水", marks = emptyList())
        assertEquals(ProsodySegmentInsufficientReason.EMPTY_MARKS, insufficient(result))
    }

    @Test
    fun `non-monotonic marks rejected`() {
        val result = ProsodyRenderSegment.segment(
            text = "山水长存",
            marks = listOf(mark(5, ProsoLevel.READ), mark(2, ProsoLevel.SENTENCE)),
        )
        assertEquals(UnsupportedReason.NON_MONOTONIC_MARKS, unsupported(result))
    }

    @Test
    fun `mark index out of range rejected`() {
        val result = ProsodyRenderSegment.segment(
            text = "山水", marks = listOf(mark(100, ProsoLevel.SENTENCE)),
        )
        assertEquals(UnsupportedReason.INDEX_OUT_OF_RANGE, unsupported(result))
    }

    @Test
    fun `rhyme final index out of range rejected`() {
        val result = ProsodyRenderSegment.segment(
            text = "山水", marks = listOf(mark(1, ProsoLevel.SENTENCE)),
            rhymeFinals = listOf(RhymeFinal("字".first(), index = 99)),
        )
        assertEquals(UnsupportedReason.INDEX_OUT_OF_RANGE, unsupported(result))
    }

    @Test
    fun `over limit coarsens to cap and reports counts`() {
        val text = "山水".repeat(16)
        val marks = (1 until 31 step 2).map { mark(it, ProsoLevel.READ) }
        val config = ProsodySegmentConfig.Default.copy(maxSegmentCount = 4)
        val result = ProsodyRenderSegment.segment(text = text, marks = marks, config = config)
        val coarsened = result as ProsodySegmentResult.Coarsened
        assertTrue(coarsened.originalCount > config.maxSegmentCount)
        assertTrue(coarsened.keptCount <= config.maxSegmentCount)
        assertEquals(CoarsenReason.OVER_LIMIT_MERGED, coarsened.reason)
        // 粗化不改下标口径：首段起于 0，末段止于文末。
        assertEquals(0, coarsened.segments.first().start)
        assertEquals(text.length, coarsened.segments.last().endExclusive)
    }

    @Test
    fun `repeated runs produce identical segments deterministically`() {
        val first = segmented(ProsodyRenderSegment.segment(threeTierText, threeTierMarks))
        val second = segmented(ProsodyRenderSegment.segment(threeTierText, threeTierMarks))
        assertEquals(first, second)
    }

    @Test
    fun `unregistered pause level rejected`() {
        val config = ProsodySegmentConfig.Default.copy(
            pauseWidthByLevel = mapOf(
                ProsoLevel.READ to 7, ProsoLevel.SENTENCE to 12,
            ),
        )
        val result = ProsodyRenderSegment.segment(
            text = threeTierText, marks = threeTierMarks, config = config,
        )
        assertEquals(UnsupportedReason.UNREGISTERED_PAUSE_LEVEL, unsupported(result))
    }

    @Test
    fun `non positive flow unit rejected`() {
        val config = ProsodySegmentConfig.Default.copy(charsPerFlowUnit = 0)
        val result = ProsodyRenderSegment.segment(
            text = threeTierText, marks = threeTierMarks, config = config,
        )
        assertEquals(UnsupportedReason.INVALID_FLOW_UNIT, unsupported(result))
    }

    @Test
    fun `beat intervals are contiguous and non overlapping`() {
        val segments = segmented(ProsodyRenderSegment.segment(threeTierText, threeTierMarks))
        assertTrue(segments.all { it.beatEndMs > it.beatStartMs })
        for (i in 1 until segments.size) {
            assertEquals(segments[i - 1].beatEndMs, segments[i].beatStartMs)
        }
    }

    @Test
    fun `blank text rejected as insufficient data`() {
        val result = ProsodyRenderSegment.segment(text = "  　", marks = emptyList())
        assertEquals(ProsodySegmentInsufficientReason.BLANK_TEXT, insufficient(result))
    }
}
