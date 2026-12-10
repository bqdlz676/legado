package io.legado.app.ui.tool.party

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * D19 关键会议全景验收：出处闸门、缺字段「待核」兜底。
 * 规格：D19 ④；路线 §7.4 缺字段标待核，不假填占位假数。
 */
class ConferenceBoardTest {

    @Test
    fun `装载会议卡片 出处缺失挡下`() {
        val bundle = ConferenceBoard.parse(
            listOf(
                mapOf("name" to "遵义会议", "year" to 1935, "source" to "S1"),
                mapOf("name" to "无来源会议", "year" to 1933),
            )
        )
        assertEquals(1, bundle.conferences.size)
        assertEquals(1, bundle.rejected)
    }

    @Test
    fun `可选字段空白回落待核`() {
        assertEquals("待核", ConferenceBoard.orPending(null))
        assertEquals("待核", ConferenceBoard.orPending("   "))
        assertEquals("遵义", ConferenceBoard.orPending("遵义"))
    }

    @Test
    fun `会议卡片字段齐备映射保留`() {
        val bundle = ConferenceBoard.parse(
            listOf(
                mapOf(
                    "name" to "古田会议",
                    "place" to "福建古田",
                    "year" to 1929,
                    "resolution" to "古田会议决议",
                    "source" to "S2",
                ),
            )
        )
        val conf = bundle.conferences.single()
        assertEquals("古田会议", conf.name)
        assertEquals("福建古田", conf.place)
        assertTrue(conf.significance == null)
    }
}
