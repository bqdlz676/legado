package io.legado.app.core.geo.place

import io.legado.app.core.geo.place.ancient.AncientCandidate
import io.legado.app.core.geo.place.ancient.AncientNameLookup
import io.legado.app.core.geo.place.ancient.AncientRecord
import io.legado.app.core.geo.place.ancient.AncientResult
import io.legado.app.core.geo.place.ancient.AncientTable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 古地名今地映射层单测（纯 JVM，只用 org.junit）。
 * 覆盖：置信度降序、平局今名升序、一名多地候选、查无原样留痕、空名兜底、表册不可变。
 */
class AncientNameTest {

    // —— 命中排序 ——

    @Test
    fun `resolved top candidate is highest confidence`() {
        val result = AncientNameLookup.lookup("长安", nowMs = 0L)
        assertTrue(result is AncientResult.Found)
        val found = result as AncientResult.Found
        assertEquals("西安", found.top.modernName)
    }

    @Test
    fun `ranked list is confidence descending`() {
        val result = AncientNameLookup.lookup("长安", nowMs = 0L)
        val ranked = (result as AncientResult.Found).ranked
        assertTrue(ranked[0].confidence > ranked[1].confidence)
        assertEquals(0.95, ranked[0].confidence, 1e-9)
    }

    @Test
    fun `equal confidence ties break by modern name ascending`() {
        val tied = listOf(
            AncientRecord(
                ancientName = "两可",
                candidates = listOf(
                    AncientCandidate("乙城", 0.8, "平局候选乙"),
                    AncientCandidate("甲城", 0.8, "平局候选甲"),
                ),
            ),
        )
        val result = AncientNameLookup.lookup("两可", records = tied, nowMs = 0L)
        val ranked = (result as AncientResult.Found).ranked
        // 依 DP5 排序口径 + 主件 AncientResolver L37：同置信平局走 LabelOrder 天干序数，甲(0) 先于乙(1)。
        assertEquals("甲城", ranked[0].modernName)
        assertEquals("乙城", ranked[1].modernName)
    }

    @Test
    fun `one name multi place yields two ranked candidates`() {
        val result = AncientNameLookup.lookup("长安", nowMs = 0L)
        val ranked = (result as AncientResult.Found).ranked
        assertEquals(2, ranked.size)
    }

    @Test
    fun `known ancient name maps to expected modern city`() {
        val result = AncientNameLookup.lookup("会稽", nowMs = 0L)
        assertTrue(result is AncientResult.Found)
        assertEquals("绍兴", (result as AncientResult.Found).top.modernName)
    }

    @Test
    fun `facade found record keeps ancient name`() {
        val result = AncientNameLookup.lookup("金陵", nowMs = 0L)
        val found = result as AncientResult.Found
        assertEquals("金陵", found.record.ancientName)
        assertEquals("南京", found.top.modernName)
    }

    // —— 兜底留痕 ——

    @Test
    fun `unknown ancient name missed with original preserved`() {
        val result = AncientNameLookup.lookup("幽燕", nowMs = 0L)
        assertTrue(result is AncientResult.Missed)
        assertEquals("幽燕", (result as AncientResult.Missed).ancientName)
    }

    @Test
    fun `missed result carries trace note`() {
        val result = AncientNameLookup.lookup("不存在的古名", nowMs = 0L)
        val missed = result as AncientResult.Missed
        assertTrue(missed.trace.isNotBlank())
    }

    @Test
    fun `blank ancient name falls back to missed`() {
        val result = AncientNameLookup.lookup("", nowMs = 0L)
        assertTrue(result is AncientResult.Missed)
        assertTrue(AncientNameLookup.lookup(null, nowMs = 0L) is AncientResult.Missed)
    }

    // —— 表册不可变与口径 ——

    @Test
    fun `miss lookup does not mutate sample table`() {
        val before = AncientTable.SAMPLE.size
        AncientNameLookup.lookup("查无此名", nowMs = 0L)
        AncientNameLookup.lookup("另一个查无", nowMs = 0L)
        assertEquals(before, AncientTable.SAMPLE.size)
    }

    @Test
    fun `all sample candidates carry confidence in zero one range`() {
        val all = AncientTable.SAMPLE.flatMap { it.candidates }
        assertTrue(all.all { it.confidence >= 0.0 && it.confidence <= 1.0 })
        assertEquals(9, all.size)
    }
}
