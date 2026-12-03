package io.legado.app.core.text.layout.annotate

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 读者批注几何内核单测：划线贴边、波浪采样、高亮切块叠标、边注引出线顺延与合并、
 * 越界钳制、统计口径。纯 JVM 夹具，不读资产、不联网、不引用 core 任何兄弟包。
 */
class AnnotateGeometryTest {

    private val page = PageBounds(0f, 0f, 400f, 600f)

    private fun rect(l: Float, t: Float, r: Float, b: Float) = AnnotateRect(l, t, r, b)

    private fun ann(lo: Int, hi: Int, style: AnnotateStyle, noteId: String? = null) =
        Annotation(lo, hi, style, AnnotateColor.argb(255, 200, 60, 60), noteId)

    private fun color(r: Int, g: Int, b: Int) = AnnotateColor.argb(255, r, g, b)

    /** ① 横排线贴字底：线 y 落在字底下沿 + 偏移，两端对齐首字左沿与末字右沿。 */
    @Test
    fun `horizontal underline hugs glyph bottom`() {
        val geo = UnderlineGeometry(thickness = 3f, offset = 2f)
        val stroke = geo.stroke(
            first = rect(0f, 0f, 40f, 40f),
            last = rect(80f, 0f, 120f, 40f),
            orientation = Orientation.HORIZONTAL,
            style = AnnotateStyle.UNDERLINE,
        )

        assertNotNull(stroke)
        assertEquals(3f, stroke!!.thickness, 1e-6f)
        assertEquals(2f, stroke.offset, 1e-6f)
        assertEquals(2, stroke.points.size)
        assertEquals(0f, stroke.points[0].x, 1e-6f)
        assertEquals(42f, stroke.points[0].y, 1e-6f)
        assertEquals(120f, stroke.points[1].x, 1e-6f)
        assertEquals(42f, stroke.points[1].y, 1e-6f)
    }

    /** ② 竖排线贴字左：线 x 落在字左沿 - 偏移，两端对齐首字上沿与末字下沿。 */
    @Test
    fun `vertical underline hugs glyph left`() {
        val geo = UnderlineGeometry(thickness = 3f, offset = 2f)
        val stroke = geo.stroke(
            first = rect(20f, 0f, 60f, 40f),
            last = rect(20f, 40f, 60f, 80f),
            orientation = Orientation.VERTICAL,
            style = AnnotateStyle.UNDERLINE,
        )

        assertNotNull(stroke)
        assertEquals(2, stroke!!.points.size)
        assertEquals(18f, stroke.points[0].x, 1e-6f)
        assertEquals(0f, stroke.points[0].y, 1e-6f)
        assertEquals(18f, stroke.points[1].x, 1e-6f)
        assertEquals(80f, stroke.points[1].y, 1e-6f)
    }

    /** ③ 波浪折线点数随周期变化：等长段内周期减半，完整周期数翻倍、点数同步翻倍。 */
    @Test
    fun `wave vertex count matches period`() {
        val longPeriod = UnderlineGeometry(3f, 0f, wavePeriod = 50f, waveAmplitude = 3f)
        val shortPeriod = UnderlineGeometry(3f, 0f, wavePeriod = 25f, waveAmplitude = 3f)

        val longStroke = longPeriod.stroke(
            first = rect(0f, 0f, 40f, 40f),
            last = rect(60f, 0f, 100f, 40f),
            orientation = Orientation.HORIZONTAL,
            style = AnnotateStyle.WAVE,
        )
        val shortStroke = shortPeriod.stroke(
            first = rect(0f, 0f, 40f, 40f),
            last = rect(60f, 0f, 100f, 40f),
            orientation = Orientation.HORIZONTAL,
            style = AnnotateStyle.WAVE,
        )

        assertNotNull(longStroke)
        assertNotNull(shortStroke)
        // 长周期 2 个完整周期 → 5 点；短周期 4 个完整周期 → 9 点。
        assertEquals(5, longStroke!!.points.size)
        assertEquals(9, shortStroke!!.points.size)
        // 拐点交替：偶点在附着边上幅，奇点在下幅。
        assertEquals(43f, shortStroke.points[0].y, 1e-6f)
        assertEquals(37f, shortStroke.points[1].y, 1e-6f)
    }

    /** ④ 高亮跨行切块：两行各成一块，首块左沿取首字起点，末块右沿取末字终点。 */
    @Test
    fun `highlight splits per line covering first and last glyph`() {
        val band = AnnotateBand(
            annotation = ann(0, 3, AnnotateStyle.HIGHLIGHT),
            rects = listOf(rect(0f, 0f, 80f, 40f), rect(0f, 50f, 120f, 90f)),
        )
        val spans = HighlightBand.layout(listOf(band))

        assertEquals(1, spans.size)
        val slices = spans[0].slices
        assertEquals(2, slices.size)
        assertEquals(0f, slices[0].rect.left, 1e-6f)
        assertEquals(120f, slices[1].rect.right, 1e-6f)
    }

    /** ⑤ 多色叠标：相交双方标 stacked、层数为 2；绘制顺序随入参序，后画者 index 大。 */
    @Test
    fun `overlapping bands mark stacked with painter order`() {
        val bands = listOf(
            AnnotateBand(ann(0, 2, AnnotateStyle.HIGHLIGHT), listOf(rect(0f, 0f, 100f, 40f))),
            AnnotateBand(ann(2, 4, AnnotateStyle.HIGHLIGHT), listOf(rect(20f, 0f, 120f, 40f))),
            AnnotateBand(ann(4, 6, AnnotateStyle.HIGHLIGHT), listOf(rect(0f, 60f, 100f, 100f))),
        )
        val spans = HighlightBand.layout(bands)
        val slices = spans.flatMap { it.slices }

        assertEquals(3, slices.size)
        assertTrue(slices[0].stacked)
        assertTrue(slices[1].stacked)
        assertFalse(slices[2].stacked)
        assertEquals(2, slices[0].stackDepth)
        assertEquals(2, slices[1].stackDepth)
        // 后画覆盖先画：bandIndex 按入参序递增。
        assertEquals(0, slices[0].bandIndex)
        assertEquals(1, slices[1].bandIndex)
        assertEquals(2, slices[2].bandIndex)
    }

    /** ⑥ 引出线起点落在正文区间几何中点。 */
    @Test
    fun `leader anchor sits at body midpoint`() {
        val area = MarginArea(360f, 0f, 400f, 600f, slotHeight = 40f, slotGap = 8f)
        val routes = MarginLeader.plan(
            requests = listOf(LeaderRequest("n1", rect(100f, 100f, 200f, 140f))),
            area = area,
        )

        assertEquals(1, routes.size)
        assertEquals(PointF(150f, 120f), routes[0].anchor)
        assertFalse(routes[0].merged)
    }

    /** ⑦ 注位与已占位重叠：顺延到下一空槽并标 pushed。 */
    @Test
    fun `colliding slot pushes down with pushed marker`() {
        val area = MarginArea(360f, 0f, 400f, 600f, slotHeight = 40f, slotGap = 8f)
        val routes = MarginLeader.plan(
            requests = listOf(
                LeaderRequest("n1", rect(100f, 100f, 200f, 140f)),
                LeaderRequest("n2", rect(100f, 100f, 200f, 140f)),
            ),
            area = area,
        )

        assertEquals(2, routes.size)
        assertFalse(routes[0].pushed)
        assertTrue(routes[1].pushed)
        assertNotNull(routes[1].slot)
        // 第二槽顺延到第一槽下沿 + 槽距：100 + 40 + 8 = 148。
        assertEquals(148f, routes[1].slot!!.y, 1e-6f)
    }

    /** ⑧ 页边放不下：转入同页尾合并桶，slot 为 null，合并序号按先后编。 */
    @Test
    fun `overflow slots merge to page tail with bucket index`() {
        val area = MarginArea(360f, 0f, 400f, 120f, slotHeight = 40f, slotGap = 8f)
        val routes = MarginLeader.plan(
            requests = listOf(
                LeaderRequest("n1", rect(100f, 40f, 200f, 80f)),
                LeaderRequest("n2", rect(100f, 40f, 200f, 80f)),
                LeaderRequest("n3", rect(100f, 40f, 200f, 80f)),
            ),
            area = area,
        )

        val merged = routes.filter { it.merged }
        assertEquals(2, merged.size)
        assertEquals(0, merged[0].mergedBucket)
        assertEquals(1, merged[1].mergedBucket)
        assertTrue(merged.all { it.slot == null })
    }

    /** ⑨ 空区间不产几何：划线为 null、高亮空切片、引出线空路由、统计不计。 */
    @Test
    fun `empty range produces no geometry`() {
        val geo = UnderlineGeometry(3f, 2f)
        assertNull(geo.stroke(rect(0f, 0f, 0f, 40f), rect(40f, 0f, 80f, 40f),
            Orientation.HORIZONTAL, AnnotateStyle.UNDERLINE))

        val emptyBand = AnnotateBand(ann(2, 2, AnnotateStyle.HIGHLIGHT), listOf(rect(0f, 0f, 40f, 40f)))
        val spans = HighlightBand.layout(listOf(emptyBand))
        assertTrue(spans[0].slices.isEmpty())

        val routes = MarginLeader.plan(
            requests = listOf(LeaderRequest("n", rect(0f, 0f, 0f, 40f))),
            area = MarginArea(360f, 0f, 400f, 600f, 40f, 8f),
        )
        assertTrue(routes.isEmpty())

        val stats = AnnotateStats()
        stats.recordAnnotation(ann(3, 3, AnnotateStyle.UNDERLINE))
        assertEquals(0, stats.annotationCount)
    }

    /** ⑩ 坐标越出页版心：钳回边界并标 clamped；页内坐标不动。 */
    @Test
    fun `out-of-page coordinates are clamped with marker`() {
        val geo = UnderlineGeometry(3f, 2f)
        val stroke = geo.stroke(
            first = rect(0f, 0f, 40f, 40f),
            last = rect(420f, 0f, 460f, 40f),
            orientation = Orientation.HORIZONTAL,
            style = AnnotateStyle.UNDERLINE,
            page = page,
        )

        assertNotNull(stroke)
        assertTrue(stroke!!.clamped)
        assertTrue(stroke.points.all { it.x <= page.right && it.y >= page.top })

        val band = AnnotateBand(ann(0, 1, AnnotateStyle.HIGHLIGHT), listOf(rect(0f, 0f, 460f, 40f)))
        val slices = HighlightBand.layout(listOf(band), page = page).flatMap { it.slices }
        assertTrue(slices[0].clamped)
        assertEquals(page.right, slices[0].rect.right, 1e-6f)
    }

    /** ⑪ 统计与输入一致：总数、各样式计数、切块、叠标、顺延逐项对齐回放序列。 */
    @Test
    fun `stats match recorded input sequence`() {
        val stats = AnnotateStats()

        stats.recordAnnotation(ann(0, 2, AnnotateStyle.UNDERLINE))
        stats.recordAnnotation(ann(2, 4, AnnotateStyle.UNDERLINE))
        stats.recordAnnotation(ann(4, 6, AnnotateStyle.WAVE))
        stats.recordAnnotation(ann(6, 8, AnnotateStyle.HIGHLIGHT))

        stats.recordSlice(stacked = false)
        stats.recordSlice(stacked = false)
        stats.recordSlice(stacked = true)
        stats.recordSlice(stacked = false)

        stats.recordLeader(LeaderRoute("n1", PointF(0f, 0f), PointF(0f, 0f),
            pushed = true, merged = false, mergedBucket = -1, clamped = false))
        stats.recordLeader(LeaderRoute("n2", PointF(0f, 0f), PointF(0f, 0f),
            pushed = false, merged = false, mergedBucket = -1, clamped = false))

        val snap = stats.snapshot()
        assertEquals(4, snap.annotationCount)
        assertEquals(2, snap.countOf(AnnotateStyle.UNDERLINE))
        assertEquals(1, snap.countOf(AnnotateStyle.WAVE))
        assertEquals(1, snap.countOf(AnnotateStyle.HIGHLIGHT))
        assertEquals(4, snap.sliceCount)
        assertEquals(1, snap.stackedCount)
        assertEquals(1, snap.pushedCount)
    }

    /** 附：样式厚度标记——描边线类带厚，色带与便签不带厚。 */
    @Test
    fun `style thickness marker matches kind`() {
        assertTrue(AnnotateStyle.UNDERLINE.carriesThickness)
        assertTrue(AnnotateStyle.DOUBLE_LINE.carriesThickness)
        assertTrue(AnnotateStyle.WAVE.carriesThickness)
        assertFalse(AnnotateStyle.HIGHLIGHT.carriesThickness)
        assertFalse(AnnotateStyle.NOTE_STICKY.carriesThickness)
    }

    /** 附：颜色值对象四通道可回读；透明色标记与不透明区分。 */
    @Test
    fun `color channels decode from argb`() {
        val c = AnnotateColor.argb(128, 10, 200, 90)
        assertEquals(128, c.alpha)
        assertEquals(10, c.red)
        assertEquals(200, c.green)
        assertEquals(90, c.blue)
        assertFalse(c.isOpaque)
        assertTrue(AnnotateColor.argb(255, 1, 2, 3).isOpaque)
    }

    /** 附：起止颠倒的批注归一化后取 min/max，空批注两端相等。 */
    @Test
    fun `reversed annotation normalizes ends`() {
        val reversed = Annotation(7, 2, AnnotateStyle.WAVE, color(1, 2, 3))
        assertEquals(2, reversed.lo)
        assertEquals(7, reversed.hi)
        assertFalse(reversed.isEmpty)
        assertTrue(ann(4, 4, AnnotateStyle.NOTE_STICKY).isEmpty)
    }
}
