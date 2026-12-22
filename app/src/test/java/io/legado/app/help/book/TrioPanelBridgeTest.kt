package io.legado.app.help.book

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * KNOW-TRIO-01 四要素聚合器单测：地点+人物+事件+出处合一、source/confidence 随行、缺条目回落未收录卡。
 */
class TrioPanelBridgeTest {

    @Test
    fun `四要素合一聚合带出处与置信`() {
        val place = TrioPlace(
            placeId = "p-changan", name = "长安", note = "西汉都城",
            source = "《史记·高祖本纪》", confidence = TrioConfidence.HIGH,
        )
        val persons = listOf(
            TrioPerson("ps-liubang", "刘邦", "主角", "《史记·卷八》", TrioConfidence.HIGH),
            TrioPerson("ps-zhangliang", "张良", "谋臣", "《史记·卷五十五》", TrioConfidence.MEDIUM),
        )
        val events = listOf(
            TrioEvent("e-gao", "定都关中", "第3回", "《史记·留侯世家》", TrioConfidence.LOW),
        )

        val panel = TrioPanelBridge.assemble(place, persons, events, "史记·卷八·高祖本纪")

        assertFalse(panel.missing)
        assertEquals("", panel.message)
        assertEquals("长安", panel.place!!.name)
        assertEquals(2, panel.persons.size)
        assertEquals(1, panel.events.size)
        assertEquals("史记·卷八·高祖本纪", panel.citation)
        // 每条人物 / 事件都带出处与置信
        panel.persons.forEach {
            assertTrue(it.source.isNotBlank())
            assertTrue(it.confidence.wire.isNotBlank())
        }
        panel.events.forEach {
            assertTrue(it.source.isNotBlank())
            assertTrue(it.confidence.wire.isNotBlank())
        }
    }

    @Test
    fun `地点缺条目回落未收录卡不弹空`() {
        val panel = TrioPanelBridge.assemble(
            place = null,
            persons = listOf(TrioPerson("x", "无名氏", "路人", "待考", TrioConfidence.LOW)),
            events = emptyList(),
            citation = "",
        )
        assertTrue(panel.missing)
        assertEquals(TrioPanelBridge.MISSING_MESSAGE, panel.message)
        assertTrue(panel.citation.isEmpty())
    }

    @Test
    fun `地点名为空视同缺条目`() {
        val blank = TrioPlace("p-x", "", "注记", "出处", TrioConfidence.MEDIUM)
        val panel = TrioPanelBridge.assemble(blank, emptyList(), emptyList(), "")
        assertTrue(panel.missing)
        assertEquals(TrioPanelBridge.MISSING_MESSAGE, panel.message)
    }

    @Test
    fun `置信口径三档可解析`() {
        assertEquals(TrioConfidence.HIGH, TrioConfidence.of("high"))
        assertEquals(TrioConfidence.MEDIUM, TrioConfidence.of("medium"))
        assertEquals(TrioConfidence.LOW, TrioConfidence.of("low"))
        assertEquals(TrioConfidence.LOW, TrioConfidence.of(null))
        assertFalse(TrioConfidence.LOW.canDefault)
        assertTrue(TrioConfidence.MEDIUM.canDefault)
    }
}
