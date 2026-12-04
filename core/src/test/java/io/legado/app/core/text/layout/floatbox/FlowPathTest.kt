package io.legado.app.core.text.layout.floatbox

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 绕排路径单测：占位外的可用段切分（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件口径：无占位给整行一段；占位按半开纵向区间相交；
 * 多占位横向区间合并后取反；FULL_BLEED 整行阻断。每条用例标注「改坏哪条规则会让它红」。
 */
class FlowPathTest {

    private val path = FlowPath(pageWidth = 100f)

    @Test
    fun `占位外给完整一段`() {
        // 改坏：空占位列表误切出缝，段数 >1 即红。
        val segments = path.segmentsOf(y = 0f, boxes = emptyList())

        assertEquals(1, segments.size)
        assertEquals(0f, segments[0].xStart, 0.001f)
        assertEquals(100f, segments[0].xEnd, 0.001f)
        assertEquals(100f, segments[0].width, 0.001f)
    }

    @Test
    fun `单占位切开左右两段`() {
        // 改坏：占用区间未参与取反，右侧段丢失即红。
        val box = FloatRect(20f, 0f, 30f, 40f, FloatAlign.LEFT, clamped = false)
        val segments = path.segmentsOf(y = 0f, boxes = listOf(box))

        assertEquals(2, segments.size)
        assertEquals(0f, segments[0].xStart, 0.001f)
        assertEquals(20f, segments[0].xEnd, 0.001f)
        assertEquals(50f, segments[1].xStart, 0.001f)
        assertEquals(100f, segments[1].xEnd, 0.001f)
    }

    @Test
    fun `跨行占位只覆盖其纵向区间内的行`() {
        // 改坏：相交口径写成闭区间，占位底沿下一行被误挡即红。
        val box = FloatRect(0f, 0f, 30f, 40f, FloatAlign.LEFT, clamped = false)

        val upper = path.segmentsOf(y = 20f, boxes = listOf(box))
        assertEquals(1, upper.size)
        assertEquals(30f, upper[0].xStart, 0.001f)

        val below = path.segmentsOf(y = 40f, boxes = listOf(box))
        assertEquals(1, below.size)
        assertEquals(0f, below[0].xStart, 0.001f)
    }

    @Test
    fun `相邻相接占用合并不留零宽缝`() {
        // 改坏：合并口径把相接当重叠外，会在接缝处产出零宽段。
        val left = FloatRect(0f, 0f, 30f, 20f, FloatAlign.LEFT, clamped = false)
        val right = FloatRect(30f, 0f, 30f, 20f, FloatAlign.RIGHT, clamped = false)
        val segments = path.segmentsOf(y = 0f, boxes = listOf(left, right))

        assertEquals(1, segments.size)
        assertEquals(60f, segments[0].xStart, 0.001f)
        assertEquals(100f, segments[0].xEnd, 0.001f)
    }

    @Test
    fun `full bleed 占位整行阻断无可用段`() {
        // 改坏：独占行未记整行占用，同行漏出侧段即红。
        val box = FloatRect(0f, 0f, 60f, 20f, FloatAlign.FULL_BLEED, clamped = false)
        val segments = path.segmentsOf(y = 0f, boxes = listOf(box))

        assertTrue(segments.isEmpty())
    }
}
