package io.legado.app.core.text.layout.floatbox

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 绕排落版与统计单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单①–⑩：Left 绕右、Right 绕左、Center 两侧绕、FullBleed 独占、
 * 多图各占一段、越界钳制、不足顺延、整行取整、段完整性、统计一致；
 * 附分页预留与无位兜底。夹具版心宽 100、高 200、行高 20，行序号 0 起。
 */
class FloatLayoutTest {

    private val metrics = LayoutMetrics(pageWidth = 100f, pageHeight = 200f, lineHeight = 20f)

    private fun lines(count: Int = 10): List<CandidateLine> =
        (0 until count).map { CandidateLine(it, it * 20f) }

    private fun box(align: FloatAlign, w: Float, h: Float, rawX: Float = 0f, rawY: Float = 0f): FloatRect =
        FloatRect.of(rawX, rawY, w, h, align, metrics.pageWidth, metrics.pageHeight)

    @Test
    fun `left 贴段首文字从右侧段绕排`() {
        val result = FloatLayout.place(box(FloatAlign.LEFT, 30f, 40f), lines(), metrics)

        assertTrue(result.placed)
        assertFalse(result.deferred)
        val rect = requireNotNull(result.rect) { "落版矩形应在场" }
        assertEquals(0f, rect.x, 0.001f)
        val side = FlowPath(metrics.pageWidth).segmentsOf(0f, listOf(rect))
        assertEquals(1, side.size)
        assertEquals(30f, side[0].xStart, 0.001f)
        assertEquals(100f, side[0].xEnd, 0.001f)
    }

    @Test
    fun `right 贴段末文字从左侧段绕排`() {
        val result = FloatLayout.place(box(FloatAlign.RIGHT, 30f, 40f), lines(), metrics)

        assertTrue(result.placed)
        val rect = requireNotNull(result.rect) { "落版矩形应在场" }
        assertEquals(70f, rect.x, 0.001f)
        val side = FlowPath(metrics.pageWidth).segmentsOf(0f, listOf(rect))
        assertEquals(1, side.size)
        assertEquals(0f, side[0].xStart, 0.001f)
        assertEquals(70f, side[0].xEnd, 0.001f)
    }

    @Test
    fun `center 落段内居中文字两侧都绕`() {
        val result = FloatLayout.place(box(FloatAlign.CENTER, 30f, 40f), lines(), metrics)

        assertTrue(result.placed)
        val rect = requireNotNull(result.rect) { "落版矩形应在场" }
        assertEquals(35f, rect.x, 0.001f)
        val sides = FlowPath(metrics.pageWidth).segmentsOf(0f, listOf(rect))
        assertEquals(2, sides.size)
        assertEquals(0f, sides[0].xStart, 0.001f)
        assertEquals(35f, sides[0].xEnd, 0.001f)
        assertEquals(65f, sides[1].xStart, 0.001f)
        assertEquals(100f, sides[1].xEnd, 0.001f)
    }

    @Test
    fun `full bleed 独占整行同行不排文字`() {
        val result = FloatLayout.place(box(FloatAlign.FULL_BLEED, 100f, 20f), lines(), metrics)

        assertTrue(result.placed)
        val rect = requireNotNull(result.rect) { "落版矩形应在场" }
        val onRow = FlowPath(metrics.pageWidth).segmentsOf(0f, listOf(rect))
        assertTrue(onRow.isEmpty())
        val nextRow = FlowPath(metrics.pageWidth).segmentsOf(20f, listOf(rect))
        assertEquals(1, nextRow.size)
        assertEquals(100f, nextRow[0].width, 0.001f)
    }

    @Test
    fun `多图同页各占一段中间留文字段`() {
        val first = FloatLayout.place(box(FloatAlign.LEFT, 30f, 40f), lines(), metrics)
        val firstRect = requireNotNull(first.rect) { "首图矩形应在场" }
        val second = FloatLayout.place(
            box(FloatAlign.RIGHT, 30f, 40f),
            lines(),
            metrics,
            existing = listOf(firstRect),
        )

        assertTrue(second.placed)
        val secondRect = requireNotNull(second.rect) { "次图矩形应在场" }
        val segments = FlowPath(metrics.pageWidth)
            .segmentsOf(0f, listOf(firstRect, secondRect))
        assertEquals(1, segments.size)
        assertEquals(30f, segments[0].xStart, 0.001f)
        assertEquals(70f, segments[0].xEnd, 0.001f)
    }

    @Test
    fun `越界坐标钳到可用区并标 clamped`() {
        // 改坏：钳制把越界值留作原值或漏标 clamped，均应红。
        val near = FloatRect.of(120f, 220f, 30f, 20f, FloatAlign.LEFT, 100f, 200f)
        assertTrue(near.clamped)
        assertEquals(70f, near.x, 0.001f)
        assertEquals(180f, near.y, 0.001f)

        val wide = FloatRect.of(0f, 0f, 120f, 20f, FloatAlign.LEFT, 100f, 200f)
        assertTrue(wide.clamped)
        assertEquals(100f, wide.w, 0.001f)
    }

    @Test
    fun `当前行空间不足顺延下一可用行并标 deferred`() {
        val occupant = FloatLayout.place(box(FloatAlign.LEFT, 80f, 40f), lines(), metrics)
        val occupantRect = requireNotNull(occupant.rect) { "占位矩形应在场" }
        val late = FloatLayout.place(
            box(FloatAlign.LEFT, 30f, 20f),
            lines(),
            metrics,
            existing = listOf(occupantRect),
        )

        assertTrue(late.placed)
        assertTrue(late.deferred)
        assertEquals(0, late.deferredFromOrdinal)
        assertEquals(2, late.rowOrdinal)
    }

    @Test
    fun `consumedRows 等于图高向上折成的整行数`() {
        assertEquals(3, FloatLayout.consumedRowsOf(45f, 20f))
        assertEquals(2, FloatLayout.consumedRowsOf(40f, 20f))
        assertEquals(1, FloatLayout.consumedRowsOf(1f, 20f))
        assertEquals(0, FloatLayout.consumedRowsOf(0f, 20f))

        val result = FloatLayout.place(box(FloatAlign.LEFT, 30f, 45f), lines(), metrics)
        assertEquals(3, result.consumedRows)
    }

    @Test
    fun `segmentsOf 在无占位时给整行完整一段`() {
        val segments = FlowPath(metrics.pageWidth).segmentsOf(0f, emptyList())
        assertEquals(1, segments.size)
        assertEquals(0f, segments[0].xStart, 0.001f)
        assertEquals(100f, segments[0].xEnd, 0.001f)
    }

    @Test
    fun `统计占位数钳制数顺延数与输入一致`() {
        val ok = FloatResult(
            placed = true, deferred = false, deferredFromOrdinal = 0, rowOrdinal = 0,
            rect = box(FloatAlign.LEFT, 30f, 40f), consumedRows = 2, segmentIndex = 0,
        )
        val clamped = FloatResult(
            placed = true, deferred = false, deferredFromOrdinal = 0, rowOrdinal = 1,
            rect = box(FloatAlign.LEFT, 30f, 40f, rawX = 120f), consumedRows = 2, segmentIndex = 0,
        )
        val late = FloatResult(
            placed = true, deferred = true, deferredFromOrdinal = 0, rowOrdinal = 1,
            rect = box(FloatAlign.LEFT, 30f, 20f), consumedRows = 1, segmentIndex = 0,
        )
        val none = FloatResult(
            placed = false, deferred = true, deferredFromOrdinal = 0, rowOrdinal = null,
            rect = null, consumedRows = 0, segmentIndex = null,
        )

        val stats = FloatStatsOps.summarize(listOf(ok, clamped, late, none))

        assertEquals(4, stats.boxCount)
        assertEquals(3, stats.placedCount)
        assertEquals(1, stats.clampedCount)
        assertEquals(2, stats.deferredCount)
        assertEquals(5, stats.occupiedRows)
    }

    @Test
    fun `分页预留声明图前图后绑定行`() {
        val deferred = FloatLayout.place(box(FloatAlign.LEFT, 80f, 20f), lines(), metrics)
        val reserve = FloatReserveOps.declare(deferred, lines(), keepTop = 1, keepBottom = 1)

        assertTrue(reserve.keepWithNext)
        // 图落在页首锚点行：图前无相邻行可绑（越界跳过不补造），图后首行 ordinal=1。
        assertEquals(0, reserve.topReserve.size)
        assertEquals(1, reserve.bottomReserve.size)
        assertEquals(1, reserve.bottomReserve[0].ordinal)
    }

    @Test
    fun `整页无位落版失败并留 deferred 空矩形`() {
        val occupant = FloatLayout.place(box(FloatAlign.LEFT, 80f, 200f), lines(), metrics)
        val occupantRect = requireNotNull(occupant.rect) { "占位矩形应在场" }
        val none = FloatLayout.place(
            box(FloatAlign.FULL_BLEED, 100f, 20f),
            lines(),
            metrics,
            existing = listOf(occupantRect),
        )

        assertFalse(none.placed)
        assertTrue(none.deferred)
        assertNull(none.rect)
        assertNull(none.rowOrdinal)
    }

    @Test
    fun `纵向超出版心高顺延不压行底`() {
        val tall = box(FloatAlign.LEFT, 30f, 210f)
        val result = FloatLayout.place(tall, lines(), metrics)

        // 超高先钳到版心高 200：占 10 行，首行底沿贴齐版心高，落版不顺延。
        assertTrue(result.placed)
        assertFalse(result.deferred)
        assertEquals(10, result.consumedRows)
    }
}
