package io.legado.app.core.geoevolve

import io.legado.app.core.geoevolve.era.EraChronology
import io.legado.app.core.geoevolve.era.EraQuery
import io.legado.app.core.geoevolve.era.EraTable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 朝代年号沿革（era）子包单测（纯 JVM，只用 org.junit）。
 * 覆盖：同元消歧、唯一命中、查无留痕、年份归属、开口承接、序列升序、确定性、表册不可变。
 */
class EraTest {

    @Test
    fun `同名年号消歧出歧义多候选`() {
        val q = EraChronology.query("太和", nowMs = 0L)
        assertTrue(q is EraQuery.Ambiguous)
        assertEquals(2, (q as EraQuery.Ambiguous).ranked.size)
    }

    @Test
    fun `歧义候选平局按朝代升序兜底`() {
        val q = EraChronology.query("太和", nowMs = 0L)
        val ranked = (q as EraQuery.Ambiguous).ranked
        assertEquals("北魏", ranked[0].reign.dynasty)
        assertEquals("唐", ranked[1].reign.dynasty)
    }

    @Test
    fun `唯一命中返回年号记录`() {
        val q = EraChronology.query("贞观", nowMs = 0L)
        assertTrue(q is EraQuery.Found)
        assertEquals("唐", (q as EraQuery.Found).reign.dynasty)
    }

    @Test
    fun `查无年号保留原名留痕`() {
        val q = EraChronology.query("天册万岁", nowMs = 0L)
        assertTrue(q is EraQuery.Missed)
        assertEquals("天册万岁", (q as EraQuery.Missed).eraName)
    }

    @Test
    fun `空名与 null 兜底查无`() {
        assertTrue(EraChronology.query("", nowMs = 0L) is EraQuery.Missed)
        assertTrue(EraChronology.query(null, nowMs = 0L) is EraQuery.Missed)
    }

    @Test
    fun `年份归属命中年号区间`() {
        val q = EraChronology.locate(630, nowMs = 0L)
        assertTrue(q is EraQuery.Found)
        assertEquals("贞观", (q as EraQuery.Found).reign.eraName)
    }

    @Test
    fun `年份归属建安区间且闭合优先于开口`() {
        val q = EraChronology.locate(200, nowMs = 0L)
        assertTrue(q is EraQuery.Found)
        assertEquals("建安", (q as EraQuery.Found).reign.eraName)
    }

    @Test
    fun `未覆盖年份查无`() {
        val q = EraChronology.locate(-200, nowMs = 0L)
        assertTrue(q is EraQuery.Missed)
    }

    @Test
    fun `开口区间承接起始年归属`() {
        val q = EraChronology.locate(23, nowMs = 0L)
        assertTrue(q is EraQuery.Found)
        assertEquals("更始", (q as EraQuery.Found).reign.eraName)
    }

    @Test
    fun `序列按元年升序展开`() {
        val seq = EraChronology.ordered(nowMs = 0L)
        assertEquals("建元", seq.first().eraName)
        assertEquals(-140, seq.first().startYear)
    }

    @Test
    fun `序列同输入两次逐位一致`() {
        val a = EraChronology.ordered(nowMs = 0L)
        val b = EraChronology.ordered(nowMs = 0L)
        assertEquals(a, b)
    }

    @Test
    fun `唯一命中回执候选仅一条`() {
        val q = EraChronology.query("建安", nowMs = 0L)
        assertEquals(1, (q as EraQuery.Found).ranked.size)
    }

    @Test
    fun `样本表查询不回写表册`() {
        val before = EraTable.SAMPLE.size
        EraChronology.query("查无此号", nowMs = 0L)
        EraChronology.locate(9999, nowMs = 0L)
        assertEquals(before, EraTable.SAMPLE.size)
    }
}
