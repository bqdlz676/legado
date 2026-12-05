package io.legado.app.ui.tool.party

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * D19 长征路线验收：17 段序号连续性、反事实白名单（仅四渡赤水第 7 段）。
 * 规格：D19 ③；拍板口径：其余 16 段只展示不反事实。
 */
class MarchRouteTest {

    private fun segment(index: Int) = MarchSegment(
        segIndex = index,
        name = "第 $index 段",
        fromPlace = "起点",
        toPlace = "终点",
        fromLat = null,
        fromLng = null,
        toLat = null,
        toLng = null,
        via = emptyList(),
        year = 1934,
        mileage = null,
        days = null,
        altitude = null,
        telegram = null,
        source = "S1",
        confidence = "medium",
    )

    @Test
    fun `1 至 17 段连续无缺判为连续`() {
        val segments = (1..17).map { segment(it) }
        val report = MarchRoute.validateIndices(segments)
        assertTrue(report.contiguous)
        assertTrue(report.missing.isEmpty())
        assertTrue(report.duplicates.isEmpty())
    }

    @Test
    fun `缺段与重复段分别登记`() {
        val segments = (1..16).map { segment(it) } + segment(3)
        val report = MarchRoute.validateIndices(segments)
        assertEquals(listOf(17), report.missing)
        assertEquals(listOf(3), report.duplicates)
        assertFalse(report.contiguous)
    }

    @Test
    fun `反事实白名单仅四渡赤水段`() {
        assertTrue(MarchRoute.isCounterfactual(MarchRoute.COUNTERFACTUAL_SEG_INDEX))
        assertFalse(MarchRoute.isCounterfactual(1))
        assertFalse(MarchRoute.isCounterfactual(17))
    }

    @Test
    fun `装载段出处闸门 无来源段挡下`() {
        val bundle = MarchRoute.parse(
            listOf(
                mapOf("segIndex" to 1, "name" to "瑞金出发", "fromPlace" to "瑞金"),
                mapOf("segIndex" to 2, "name" to "湘江", "fromPlace" to "全州", "source" to "S1"),
            )
        )
        assertEquals(1, bundle.segments.size)
        assertEquals(1, bundle.rejected)
    }
}
