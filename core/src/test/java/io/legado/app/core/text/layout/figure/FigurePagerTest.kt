package io.legado.app.core.text.layout.figure

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 整版分页单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单⑤整图不切下推标 pushed、⑥超整页高降级 fitPage、
 * ⑦图组连续同页、⑧图组放不下整组下推标 groupPushed。
 * 夹具版心宽 100、高 200；图框为直接构造，绕开缩放阶段只验分页裁决。
 */
class FigurePagerTest {

    private val metrics = FigureMetrics(contentWidth = 100f, contentHeight = 200f, bodyFontSize = 10f)

    private fun box(id: String, height: Float, width: Float = 100f, groupId: String? = null) =
        FigureBox(
            id = id,
            rawWidth = width,
            rawHeight = height,
            caption = null,
            figureNo = null,
            groupId = groupId,
            width = width,
            height = height,
            scale = 1f,
            shrunk = false,
        )

    @Test
    fun `整块放不下整图下推标 pushed`() {
        // 改坏：半图留在上一页，或下推不打 pushed 标记，即红。
        val plan = FigurePager.plan(
            listOf(box("a", 150f), box("b", 100f)),
            emptyMap(),
            metrics,
        )

        assertEquals(2, plan.pages.size)
        assertFalse(plan.all[0].pushed)
        assertTrue(plan.all[1].pushed)
        assertFalse(plan.all[1].groupPushed)
    }

    @Test
    fun `超整页高降级缩到整页高并标 fitPage`() {
        // 改坏：超页图仍按原高留位，或降级不打 fitPage，即红。
        val plan = FigurePager.plan(listOf(box("tall", 300f, width = 150f)), emptyMap(), metrics)
        val placed = plan.all.single()

        assertTrue(placed.fitPage)
        assertEquals(200f, placed.box.height, 0.001f)
        assertEquals(100f, placed.box.width, 0.001f)
    }

    @Test
    fun `同组两图连续落在同一页`() {
        // 改坏：组内两图被拆到两页，即红。
        val plan = FigurePager.plan(
            listOf(box("g1", 80f, groupId = "g"), box("g2", 80f, groupId = "g")),
            emptyMap(),
            metrics,
        )

        assertEquals(1, plan.pages.size)
        assertEquals(2, plan.pages[0].size)
    }

    @Test
    fun `图组放不下整组下推标 groupPushed`() {
        // 改坏：组拆开放，或下推只打 pushed 不打 groupPushed，即红。
        val plan = FigurePager.plan(
            listOf(
                box("s", 150f),
                box("g1", 80f, groupId = "g"),
                box("g2", 80f, groupId = "g"),
            ),
            emptyMap(),
            metrics,
        )

        assertEquals(2, plan.pages.size)
        val group = plan.all.drop(1)
        assertEquals(2, group.size)
        assertTrue(group.all { it.groupPushed })
        assertTrue(group.none { it.pushed })
    }
}
