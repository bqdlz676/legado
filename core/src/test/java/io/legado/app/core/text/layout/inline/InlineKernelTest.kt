package io.legado.app.core.text.layout.inline

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 行内混排切片内核单测：覆盖守恒、超宽再切、占高合计、整行高取最大、页末续接、
 * 占位整块推走、图文不重叠、空行兜底、连续注锚分片、统计对账。
 * 纯 JVM 夹具，不读资产、不联网、不依赖既有包。
 */
class InlineKernelTest {

    /** 脚本化片段：正文串与占位槽两种入参，装配时顺序累计序号游标。 */
    private sealed interface Seg
    private data class BodySeg(val text: String) : Seg
    private data class PlaceSeg(val kind: InlineKind, val rows: Int) : Seg

    /** 按脚本片段装配轻量行模型，返回元素序列与整行序号总长。 */
    private fun buildLine(vararg segments: Seg): Pair<List<InlineItem>, Int> {
        val items = ArrayList<InlineItem>()
        var ordinal = 0
        for (seg in segments) {
            when (seg) {
                is BodySeg -> {
                    val end = ordinal + seg.text.length
                    items += InlineItem.body(seg.text, ordinal, end)
                    ordinal = end
                }
                is PlaceSeg -> {
                    items += InlineItem.placeholder(seg.kind, ordinal, ordinal + 1, seg.rows)
                    ordinal += 1
                }
            }
        }
        return items to ordinal
    }

    private fun sliceOf(items: List<InlineItem>, lineLength: Int, lineWidth: Int) =
        InlineSlicer.slice(items, lineLength, lineWidth)

    /** ① 切片覆盖全行字数：并集不丢字、不重字，正文拼回与原文一致。 */
    @Test
    fun `① 切片覆盖全行字数不丢不重`() {
        val (items, lineLength) = buildLine(
            BodySeg("关关雎鸠在河之洲"),
            PlaceSeg(InlineKind.IMAGE, rows = 2),
            PlaceSeg(InlineKind.NOTE_ANCHOR, rows = 1),
            BodySeg("窈窕淑女"),
            PlaceSeg(InlineKind.TABLE, rows = 3),
            PlaceSeg(InlineKind.SPACE, rows = 1),
            PlaceSeg(InlineKind.DIVIDER, rows = 1),
        )
        val result = sliceOf(items, lineLength, lineWidth = 6)

        assertTrue(result.coverage.valid)
        assertEquals(lineLength, result.coverage.coveredCount)
        assertTrue(result.coverage.gaps.isEmpty())
        assertTrue(result.coverage.overlaps.isEmpty())

        val bodyText = result.slices.filter { it.kind == InlineKind.BODY }.joinToString("") { it.text }
        assertEquals("关关雎鸠在河之洲窈窕淑女", bodyText)
    }

    /** ② 正文串超宽再切：十字按每行四字切成四 / 四 / 二，单片不超宽。 */
    @Test
    fun `② 正文串超宽再切`() {
        val (items, lineLength) = buildLine(BodySeg("一二三四五六七八九十"))
        val result = sliceOf(items, lineLength, lineWidth = 4)

        val body = result.slices.filter { it.kind == InlineKind.BODY }
        assertEquals(3, body.size)
        assertEquals("一二三四", body[0].text)
        assertEquals("五六七八", body[1].text)
        assertEquals("九十", body[2].text)
        body.forEach { assertTrue(it.length <= 4) }
    }

    /** ③ 片段占高合计：正文行高 × 正文片数 + 各占位自身行高。 */
    @Test
    fun `③ 片段占高合计正确`() {
        val (items, lineLength) = buildLine(
            BodySeg("甲乙丙丁"),
            PlaceSeg(InlineKind.IMAGE, rows = 3),
            PlaceSeg(InlineKind.TABLE, rows = 2),
        )
        val result = sliceOf(items, lineLength, lineWidth = 4)

        // 正文 1 片 ×20 + 图 3×20 + 表 2×20 = 120
        assertEquals(120f, SliceHeight.stackedHeight(result.slices, 20f), 1e-6f)
    }

    /** ④ 整行高取最大片段高：三行高的图把行高顶到 60，不取合计。 */
    @Test
    fun `④ 整行高取最大片段高`() {
        val (items, lineLength) = buildLine(
            BodySeg("甲乙"),
            PlaceSeg(InlineKind.IMAGE, rows = 3),
        )
        val result = sliceOf(items, lineLength, lineWidth = 4)

        assertEquals(60f, SliceHeight.lineHeight(result.slices, 20f), 1e-6f)
    }

    /** ⑤ 截断分本页 / 下一页：splitAt 落在第三片，两侧片段数对账。 */
    @Test
    fun `⑤ 截断给本页片段与剩余片段并标 splitAt`() {
        val (items, lineLength) = buildLine(
            BodySeg("甲乙"),
            BodySeg("丙丁"),
            PlaceSeg(InlineKind.IMAGE, rows = 2),
            BodySeg("戊己"),
        )
        val result = sliceOf(items, lineLength, lineWidth = 2)
        val cont = SliceContinuation.split(result.slices, capacityRows = 2)

        assertEquals(2, cont.splitAt)
        assertEquals(2, cont.here.size)
        assertEquals(2, cont.next.size)
        assertFalse(cont.fits)
    }

    /** ⑥ 占位整块推走标 pushed：图不劈半，原样进下一页并登记进 pushed 清单。 */
    @Test
    fun `⑥ 占位元素整块推走标 pushed`() {
        val (items, lineLength) = buildLine(
            BodySeg("甲乙"),
            PlaceSeg(InlineKind.IMAGE, rows = 2),
            BodySeg("丙丁"),
        )
        val result = sliceOf(items, lineLength, lineWidth = 2)
        val cont = SliceContinuation.split(result.slices, capacityRows = 1)

        assertEquals(1, cont.splitAt)
        assertEquals(1, cont.pushed.size)
        val image = cont.pushed.first()
        assertEquals(InlineKind.IMAGE, image.kind)
        assertEquals(2, image.rows)
        assertTrue(cont.next.first() === image)
        assertEquals(1, image.length)
    }

    /** ⑦ 图上文字不重叠：图前后正文序号区间相接不相交；容量不足时后文随图推下一页。 */
    @Test
    fun `⑦ 图片段后正文从下一行起不压图`() {
        val (items, lineLength) = buildLine(
            BodySeg("前后"),
            PlaceSeg(InlineKind.IMAGE, rows = 2),
            BodySeg("后文"),
        )
        val result = sliceOf(items, lineLength, lineWidth = 2)

        val bodyBefore = result.slices.first { it.kind == InlineKind.BODY }
        val image = result.slices.first { it.kind == InlineKind.IMAGE }
        val bodyAfter = result.slices.last { it.kind == InlineKind.BODY }
        assertTrue(bodyBefore.endOrdinal <= image.startOrdinal)
        assertTrue(image.endOrdinal <= bodyAfter.startOrdinal)

        val cont = SliceContinuation.split(result.slices, capacityRows = 3)
        assertTrue(cont.here.none { it.kind == InlineKind.BODY && it.text == "后文" })
        assertEquals(bodyAfter, cont.next.first())
    }

    /** ⑧ 空行切片为空：片段表空、覆盖校验通过、统计归零，不补虚片。 */
    @Test
    fun `⑧ 空行切片为空且覆盖校验通过`() {
        val result = sliceOf(emptyList(), lineLength = 0, lineWidth = 4)

        assertTrue(result.slices.isEmpty())
        assertTrue(result.coverage.valid)
        assertEquals(0, result.coverage.coveredCount)
        assertEquals(0, InlineStats.of(result).sliceCount)
        assertEquals(InlineStats.Empty.pushedCount, InlineStats.of(result).pushedCount)
    }

    /** ⑨ 连续注锚各自成片：两个相邻注锚不并成一片，序号槽各自独立。 */
    @Test
    fun `⑨ 连续注锚各自成片`() {
        val (items, lineLength) = buildLine(
            BodySeg("甲乙"),
            PlaceSeg(InlineKind.NOTE_ANCHOR, rows = 1),
            PlaceSeg(InlineKind.NOTE_ANCHOR, rows = 1),
            BodySeg("丙丁"),
        )
        val result = sliceOf(items, lineLength, lineWidth = 2)

        val notes = result.slices.filter { it.kind == InlineKind.NOTE_ANCHOR }
        assertEquals(2, notes.size)
        assertEquals(notes[0].startOrdinal + 1, notes[1].startOrdinal)
        assertTrue(notes[0].endOrdinal <= notes[1].startOrdinal)
    }

    /** ⑩ 统计与输入一致：片段数、各档计数、推走次数、覆盖失败数逐项对账。 */
    @Test
    fun `⑩ 统计与输入一致`() {
        val (items, lineLength) = buildLine(
            BodySeg("甲乙"),
            PlaceSeg(InlineKind.IMAGE, rows = 2),
            PlaceSeg(InlineKind.NOTE_ANCHOR, rows = 1),
            BodySeg("丙丁"),
        )
        val result = sliceOf(items, lineLength, lineWidth = 2)
        val cont = SliceContinuation.split(result.slices, capacityRows = 1)
        val stats = InlineStats.of(result, cont)

        assertEquals(result.slices.size, stats.sliceCount)
        assertEquals(1, stats.countsByKind.getValue(InlineKind.IMAGE))
        assertEquals(1, stats.countsByKind.getValue(InlineKind.NOTE_ANCHOR))
        assertEquals(2, stats.countsByKind.getValue(InlineKind.BODY))
        assertEquals(1, stats.pushedCount)
        assertEquals(0, stats.coverageFailureCount)
    }

    /** ⑪ 单字超宽仍单独成片：不会因单片放不下而死循环吞字。 */
    @Test
    fun `⑪ 单字超宽单独成片不死循环`() {
        val (items, lineLength) = buildLine(BodySeg("甲乙丙"))
        val result = InlineSlicer.slice(items, lineLength, lineWidth = 1) { 2 }

        val body = result.slices.filter { it.kind == InlineKind.BODY }
        assertEquals(3, body.size)
        assertEquals("甲", body[0].text)
        assertEquals("乙", body[1].text)
        assertEquals("丙", body[2].text)
    }

    /** ⑫ 整行放下：下一页为空、splitAt 落尾、pushed 清单为空。 */
    @Test
    fun `⑫ 整行放下时剩余为空且 splitAt 落尾`() {
        val (items, lineLength) = buildLine(
            BodySeg("甲乙"),
            PlaceSeg(InlineKind.IMAGE, rows = 1),
        )
        val result = sliceOf(items, lineLength, lineWidth = 2)
        val cont = SliceContinuation.split(result.slices, capacityRows = 4)

        assertTrue(cont.fits)
        assertTrue(cont.next.isEmpty())
        assertEquals(result.slices.size, cont.splitAt)
        assertTrue(cont.pushed.isEmpty())
    }

    /** ⑬ 宽字按字宽累计：汉字记 2 单位，行宽 4 只容两字一片。 */
    @Test
    fun `⑬ 宽字按字宽累计切片`() {
        val (items, lineLength) = buildLine(BodySeg("甲乙丙丁"))
        val result = InlineSlicer.slice(items, lineLength, lineWidth = 4) { ch ->
            if (ch.code > 127) 2 else 1
        }

        val body = result.slices.filter { it.kind == InlineKind.BODY }
        assertEquals(2, body.size)
        assertEquals("甲乙", body[0].text)
        assertEquals("丙丁", body[1].text)
    }
}
