package io.legado.app.core.host.flattenheat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [FlattenHeatHost] 与 [FlattenHeatStats] 单测（纯 JVM，只用 org.junit）。
 * 断言回源：安全上限随纸性分档；焦黄阈值 800 严格大于；越界判 Failed；汇总排除 Failed 样本。
 */
class FlattenHeatHostTest {

    private val host = FlattenHeatHost()

    @Test
    fun `宣纸安全上限为五百`() {
        assertEquals(500, host.safeUpperOf(FlattenHeatPaper.Xuan))
    }

    @Test
    fun `普通纸安全上限为七百`() {
        assertEquals(700, host.safeUpperOf(FlattenHeatPaper.Plain))
    }

    @Test
    fun `厚纸安全上限为八百`() {
        assertEquals(800, host.safeUpperOf(FlattenHeatPaper.Thick))
    }

    @Test
    fun `铜版纸安全上限为九百`() {
        assertEquals(900, host.safeUpperOf(FlattenHeatPaper.Coated))
    }

    @Test
    fun `温度八百零一判焦黄`() {
        assertTrue(host.isScorched(801))
    }

    @Test
    fun `温度八百整不焦黄`() {
        assertFalse(host.isScorched(800))
    }

    @Test
    fun `温度零不焦黄`() {
        assertFalse(host.isScorched(0))
    }

    @Test
    fun `温度一千判焦黄`() {
        assertTrue(host.isScorched(1000))
    }

    @Test
    fun `区间内建议温度保留实测`() {
        assertEquals(300, host.suggestOf(300, FlattenHeatPaper.Plain))
    }

    @Test
    fun `低于起步温补到一百`() {
        assertEquals(100, host.suggestOf(40, FlattenHeatPaper.Xuan))
    }

    @Test
    fun `超宣纸上限压到五百`() {
        assertEquals(500, host.suggestOf(600, FlattenHeatPaper.Xuan))
    }

    @Test
    fun `超铜版纸上压到九百`() {
        assertEquals(900, host.suggestOf(1000, FlattenHeatPaper.Coated))
    }

    @Test
    fun `温度为零记 Empty`() {
        val m = host.judge(0, FlattenHeatPaper.Plain)
        assertEquals(FlattenHeatState.Empty, m.state)
    }

    @Test
    fun `超宣纸上限记 Degraded`() {
        val m = host.judge(600, FlattenHeatPaper.Xuan)
        assertEquals(FlattenHeatState.Degraded, m.state)
    }

    @Test
    fun `普通纸三百记 Ready`() {
        val m = host.judge(300, FlattenHeatPaper.Plain)
        assertEquals(FlattenHeatState.Ready, m.state)
    }

    @Test
    fun `温度负一判 Failed`() {
        val m = host.judge(-1, FlattenHeatPaper.Plain)
        assertEquals(FlattenHeatState.Failed, m.state)
    }

    @Test
    fun `温度一千零一判 Failed`() {
        val m = host.judge(1001, FlattenHeatPaper.Plain)
        assertEquals(FlattenHeatState.Failed, m.state)
    }

    @Test
    fun `厚纸八百整 Ready 且不焦黄`() {
        val m = host.judge(800, FlattenHeatPaper.Thick)
        assertEquals(FlattenHeatState.Ready, m.state)
        assertFalse(m.scorched)
    }

    @Test
    fun `厚纸一千记 Degraded 且焦黄`() {
        val m = host.judge(1000, FlattenHeatPaper.Thick)
        assertEquals(FlattenHeatState.Degraded, m.state)
        assertTrue(m.scorched)
    }

    @Test
    fun `汇总四态分桶与焦黄数`() {
        val models = listOf(
            host.judge(300, FlattenHeatPaper.Plain),
            host.judge(600, FlattenHeatPaper.Xuan),
            host.judge(0, FlattenHeatPaper.Plain),
            host.judge(1001, FlattenHeatPaper.Plain),
            host.judge(900, FlattenHeatPaper.Coated),
        )
        val s = FlattenHeatSummary.summarize(models)
        assertEquals(5, s.total)
        assertEquals(2, s.readyCount)
        assertEquals(1, s.degradedCount)
        assertEquals(1, s.emptyCount)
        assertEquals(1, s.failedCount)
        assertEquals(1, s.scorchedCount)
    }

    @Test
    fun `汇总非失败样本均温与最高温`() {
        val models = listOf(
            host.judge(200, FlattenHeatPaper.Plain),
            host.judge(400, FlattenHeatPaper.Plain),
            host.judge(1001, FlattenHeatPaper.Plain),
        )
        val s = FlattenHeatSummary.summarize(models)
        assertEquals(300, s.averageTemp)
        assertEquals(400, s.maxTemp)
    }

    @Test
    fun `汇总空集归零`() {
        val s = FlattenHeatSummary.summarize(emptyList<FlattenHeatModel>())
        assertEquals(0, s.total)
        assertEquals(0, s.scorchedCount)
        assertEquals(0, s.averageTemp)
        assertEquals(0, s.maxTemp)
    }

    @Test
    fun `isScorched 焦黄样本为真`() {
        val m = host.judge(900, FlattenHeatPaper.Coated)
        assertTrue(FlattenHeatSummary.isScorched(m))
    }

    @Test
    fun `起步温一百宣纸 Ready 建议保留`() {
        val m = host.judge(100, FlattenHeatPaper.Xuan)
        assertEquals(FlattenHeatState.Ready, m.state)
        assertEquals(100, m.suggested)
    }

    @Test
    fun `Failed 模型建议温度归零安全上限仍给出`() {
        val m = host.judge(1001, FlattenHeatPaper.Coated)
        assertEquals(0, m.suggested)
        assertEquals(900, m.safeUpper)
    }

    @Test
    fun `五态批均温最高温判定回带纸性上限`() {
        val models = listOf(
            host.judge(300, FlattenHeatPaper.Plain),
            host.judge(600, FlattenHeatPaper.Xuan),
            host.judge(0, FlattenHeatPaper.Plain),
            host.judge(1001, FlattenHeatPaper.Plain),
            host.judge(900, FlattenHeatPaper.Coated),
        )
        val s = FlattenHeatSummary.summarize(models)
        assertEquals(450, s.averageTemp)
        assertEquals(900, s.maxTemp)
        val xuan = host.judge(600, FlattenHeatPaper.Xuan)
        assertTrue(xuan.paper === FlattenHeatPaper.Xuan)
        assertEquals(500, xuan.safeUpper)
    }

    @Test
    fun `建议温度补下限压上限厚纸上限保留`() {
        assertEquals(100, host.suggestOf(40, FlattenHeatPaper.Xuan))
        assertEquals(500, host.suggestOf(600, FlattenHeatPaper.Xuan))
        assertEquals(800, host.suggestOf(800, FlattenHeatPaper.Thick))
        assertEquals(700, host.suggestOf(900, FlattenHeatPaper.Plain))
        val plain = host.judge(300, FlattenHeatPaper.Plain)
        assertTrue(plain.paper === FlattenHeatPaper.Plain)
    }
}
