package io.legado.app.core.geoevolve

import io.legado.app.core.geoevolve.rename.RenameChainLookup
import io.legado.app.core.geoevolve.rename.RenameOutcome
import io.legado.app.core.geoevolve.rename.RenameTable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 地名沿革映射（rename）子包单测（纯 JVM，只用 org.junit）。
 * 覆盖：链径装配、三段链、一名多地对多候选、置信度排序、查无保留古名、表册不可变。
 */
class RenameTest {

    @Test
    fun `古名直连今名唯一命中`() {
        val out = RenameChainLookup.lookup("姑苏", nowMs = 0L)
        assertTrue(out is RenameOutcome.Resolved)
        assertEquals("苏州", (out as RenameOutcome.Resolved).top.modern)
    }

    @Test
    fun `大梁映射开封`() {
        val out = RenameChainLookup.lookup("大梁", nowMs = 0L)
        assertTrue(out is RenameOutcome.Resolved)
        assertEquals("开封", (out as RenameOutcome.Resolved).top.modern)
    }

    @Test
    fun `三段链保留中间名`() {
        val out = RenameChainLookup.lookup("秣陵", nowMs = 0L)
        val top = (out as RenameOutcome.Resolved).top
        assertEquals(3, top.chain.size)
        assertEquals(listOf("秣陵", "建业", "南京"), top.chain)
    }

    @Test
    fun `三段链末端今名南京`() {
        val out = RenameChainLookup.lookup("秣陵", nowMs = 0L)
        assertEquals("南京", (out as RenameOutcome.Resolved).top.modern)
    }

    @Test
    fun `一名多地出歧义候选两条`() {
        val out = RenameChainLookup.lookup("广陵", nowMs = 0L)
        assertTrue(out is RenameOutcome.Alternatives)
        assertEquals(2, (out as RenameOutcome.Alternatives).ranked.size)
    }

    @Test
    fun `歧义候选置信度高者居首`() {
        val out = RenameChainLookup.lookup("广陵", nowMs = 0L)
        val ranked = (out as RenameOutcome.Alternatives).ranked
        assertEquals("扬州", ranked[0].modern)
        assertEquals("徐州一带", ranked[1].modern)
    }

    @Test
    fun `查无古名保留原名留痕`() {
        val out = RenameChainLookup.lookup("幽燕故地", nowMs = 0L)
        assertTrue(out is RenameOutcome.Missed)
        assertEquals("幽燕故地", (out as RenameOutcome.Missed).ancient)
    }

    @Test
    fun `空名与 null 兜底查无`() {
        assertTrue(RenameChainLookup.lookup("", nowMs = 0L) is RenameOutcome.Missed)
        assertTrue(RenameChainLookup.lookup(null, nowMs = 0L) is RenameOutcome.Missed)
    }

    @Test
    fun `查无回执带留痕短句`() {
        val out = RenameChainLookup.lookup("不存在的古名", nowMs = 0L)
        assertTrue((out as RenameOutcome.Missed).trace.isNotBlank())
    }

    @Test
    fun `会稽映射绍兴`() {
        val out = RenameChainLookup.lookup("会稽", nowMs = 0L)
        assertTrue(out is RenameOutcome.Resolved)
        assertEquals("绍兴", (out as RenameOutcome.Resolved).top.modern)
    }

    @Test
    fun `样本链置信度均落在零一区间`() {
        val all = RenameTable.SAMPLE
        assertTrue(all.all { it.confidence >= 0.0 && it.confidence <= 1.0 })
        assertEquals(8, all.size)
    }

    @Test
    fun `查表不回写样本链册`() {
        val before = RenameTable.SAMPLE.size
        RenameChainLookup.lookup("查无此名", nowMs = 0L)
        RenameChainLookup.lookup("另一个查无", nowMs = 0L)
        assertEquals(before, RenameTable.SAMPLE.size)
    }
}
