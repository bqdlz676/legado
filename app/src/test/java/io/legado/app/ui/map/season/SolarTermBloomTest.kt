package io.legado.app.ui.map.season

import io.legado.app.core.world.Season
import io.legado.app.core.world.SolarTerm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * [SolarTermBloom] 单测：24 节气齐全有序、四季分段映射、未知安全回落。
 */
class SolarTermBloomTest {

    private val expectedLabels = listOf(
        "立春", "雨水", "惊蛰", "春分", "清明", "谷雨",
        "立夏", "小满", "芒种", "夏至", "小暑", "大暑",
        "立秋", "处暑", "白露", "秋分", "寒露", "霜降",
        "立冬", "小雪", "大雪", "冬至", "小寒", "大寒",
    )

    @Test
    fun `terms are twenty four and in lunar order`() {
        assertEquals(24, SolarTermBloom.count())
        assertEquals(expectedLabels, SolarTermBloom.terms().map { it.label })
    }

    @Test
    fun `spring six terms map to peach`() {
        listOf(
            SolarTerm.LICHUN, SolarTerm.YUSHUI, SolarTerm.JINGZHE,
            SolarTerm.CHUNFEN, SolarTerm.QINGMING, SolarTerm.GUAYU,
        ).forEach {
            assertEquals(BloomStage.PEACH, SolarTermBloom.stageOf(it))
        }
        assertEquals(BloomStage.PEACH, SolarTermBloom.stageFor(Season.SPRING))
    }

    @Test
    fun `summer six terms map to lotus`() {
        listOf(
            SolarTerm.LIXIA, SolarTerm.XIAOMAN, SolarTerm.MANGZHONG,
            SolarTerm.XIAZHI, SolarTerm.XIAOSHU, SolarTerm.DASHU,
        ).forEach {
            assertEquals(BloomStage.LOTUS, SolarTermBloom.stageOf(it))
        }
        assertEquals(BloomStage.LOTUS, SolarTermBloom.stageFor(Season.SUMMER))
    }

    @Test
    fun `autumn six terms map to chrysanthemum`() {
        listOf(
            SolarTerm.LIQIU, SolarTerm.CHUSHU, SolarTerm.BAILU,
            SolarTerm.QIUFEN, SolarTerm.HANLU, SolarTerm.SHUANGJIANG,
        ).forEach {
            assertEquals(BloomStage.CHRYSANTHEMUM, SolarTermBloom.stageOf(it))
        }
        assertEquals(BloomStage.CHRYSANTHEMUM, SolarTermBloom.stageFor(Season.AUTUMN))
    }

    @Test
    fun `winter six terms map to snow`() {
        listOf(
            SolarTerm.LIDONG, SolarTerm.XIAOXUE, SolarTerm.DAXUE,
            SolarTerm.DONGZHI, SolarTerm.XIAOHAN, SolarTerm.DAHAN,
        ).forEach {
            assertEquals(BloomStage.SNOW, SolarTermBloom.stageOf(it))
        }
        assertEquals(BloomStage.SNOW, SolarTermBloom.stageFor(Season.WINTER))
    }

    @Test
    fun `unknown label and wire fall back safely`() {
        assertEquals(BloomStage.PEACH, SolarTermBloom.byLabel("not-a-term"))
        assertEquals(BloomStage.PEACH, SolarTermBloom.byLabel(""))
        assertNull(SolarTermBloom.byWire("no_such_wire"))
        assertEquals(BloomStage.PEACH, SolarTermBloom.byIndex(99))
        assertEquals(BloomStage.SNOW, SolarTermBloom.byIndex(23))
    }
}
