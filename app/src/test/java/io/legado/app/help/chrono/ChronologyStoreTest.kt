package io.legado.app.help.chrono

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Test

/**
 * [ChronologyStore] 双引擎共享单例契约测试（切片-21 · 21-4）。
 *
 * 断言口径：
 * - 进程内唯一实例：阅读侧与地图侧拿到的 `instance` 恒为同一对象；
 * - 映射表定义点唯一：朝代带 / 年号 / 干支换算全部透传 [Chronology]，Store 不复制第二份表，
 *   两侧读数与内核逐值互证；
 * - 跨引擎年代一致：同一年经 Store 出的朝代 / 干支 / 时间轴与内核一致。
 */
class ChronologyStoreTest {

    @Test
    fun `store exposes the same singleton instance to both engines`() {
        // 模拟阅读引擎入口与地图引擎入口各自取实例，两者必须同一引用。
        val readerSide = ChronologyStore.instance
        val mapSide = ChronologyStore.instance
        assertSame(readerSide, mapSide)
        // object 门面本身即共享实例，不另建第二份持牌对象。
        assertSame(ChronologyStore, ChronologyStore.instance)
    }

    @Test
    fun `dynasty labels mirror the single kernel band table`() {
        val labels = ChronologyStore.dynastyLabels
        assertEquals(Chronology.bands.map { it.era }, labels)
        assertEquals(18, labels.size)
        assertEquals("西周", labels.first())
        assertEquals("清", labels.last())
    }

    @Test
    fun `dynasty and ganzhi reads match kernel year after year`() {
        // 抽样：西周 / 春秋 / 唐 / 清 / 近现代，Store 与内核逐值一致。
        for (year in listOf(-1046, -722, -400, 700, 1700, 2000)) {
            assertEquals(Chronology.dynastyOf(year), ChronologyStore.dynastyOf(year))
            assertEquals(Chronology.yearGanzhi(year), ChronologyStore.yearGanzhi(year))
        }
        assertEquals("唐", ChronologyStore.dynastyOf(700))
        assertEquals("辛酉", ChronologyStore.yearGanzhi(1))
    }

    @Test
    fun `era candidates delegate to kernel without a second era table`() {
        val cands = ChronologyStore.eraCandidates("贞观")
        assertNotNull(cands.firstOrNull())
        assertEquals("唐", cands.first().dynasty)
        assertEquals(Chronology.eraCandidates("贞观"), cands)
        assertEquals(Chronology.eraOf("洪武"), ChronologyStore.eraOf("洪武"))
    }

    @Test
    fun `timeline report shared across engines matches kernel anchor`() {
        val report = ChronologyStore.timelineReport(-722)
        val kernel = Chronology.timelineReport(-722)
        assertEquals(kernel.year, report.year)
        assertEquals(kernel.ganzhi, report.ganzhi)
        assertEquals(kernel.rows.size, report.rows.size)
        assertEquals("己未", report.ganzhi)
    }
}
