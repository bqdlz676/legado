package io.legado.app.core.chronicle

import io.legado.app.core.chronicle.ChronicleTableContract.ChronicleEvent
import io.legado.app.core.chronicle.ChronicleTableContract.ChronicleResult
import io.legado.app.core.chronicle.ChronicleTableContract.Contract
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ChronicleTableContract] 史实年表编制与纪年换算单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：年号序年自元年起重计、干支以 1984 甲子为锚循环、史实年优先、
 * 冲突两说并列、缺年份夹区间、过半落数据不足；每条用例标注「改坏哪条生产规则会让它红」。
 */
class ChronicleTableTest {

    /** 夹具快捷构造事件；默认无年号标注、无年份，便于逐条覆盖字段。 */
    private fun event(
        id: String,
        label: String = id,
        era: String? = null,
        eraYear: Int? = null,
        originalYear: Int? = null,
        factualYear: Int? = null,
    ): ChronicleEvent = ChronicleEvent(
        id = id,
        label = label,
        era = era,
        eraYear = eraYear,
        originalYear = originalYear,
        factualYear = factualYear,
    )

    @Test
    fun `年号元年换算为条目首年`() {
        // 红点：元年被当成序年 0、或首年取错，627 断言会红。
        assertEquals(627, Contract.eraToYear("贞观", 1))
    }

    @Test
    fun `年号三年按序年递进两年`() {
        // 红点：序年未折减 1（首年 + n 而非 + n - 1），629 断言会红。
        assertEquals(629, Contract.eraToYear("贞观", 3))
    }

    @Test
    fun `改元当年序年重新自一起计`() {
        // 红点：续沿前朝序数（天宝元年被算成开元三十年），741 / 742 两条断言会红。
        assertEquals(741, Contract.eraToYear("开元", 29))
        assertEquals(742, Contract.eraToYear("天宝", 1))
    }

    @Test
    fun `公元年正推干支锚点与一例循环`() {
        // 红点：锚点年取错或干 / 支错位，甲子、甲辰两条断言会红。
        assertEquals("甲子", Contract.yearToGanzhi(1984))
        assertEquals("甲辰", Contract.yearToGanzhi(2024))
    }

    @Test
    fun `干支就近逆推公元年`() {
        // 红点：六十甲子序位定位错、或周期折返方向错，逆推年会红。
        assertEquals(1984, Contract.ganzhiToYear("甲子", 1984))
        assertEquals(2024, Contract.ganzhiToYear("甲辰", 2024))
    }

    @Test
    fun `干支非法串返回空不臆断`() {
        // 红点：非法配法（甲丑奇偶不配）或串长 / 字表校验被放开，null 断言会红。
        assertNull(Contract.ganzhiToYear("甲丑", 2024))
        assertNull(Contract.ganzhiToYear("甲子甲", 2024))
        assertNull(Contract.ganzhiToYear("戊巳", 2024))
    }

    @Test
    fun `公元年零与负数落拒绝态`() {
        // 红点：≤0 年份被当成合法年入表，Rejected 类型与理由断言会红。
        val zero = Contract.build(listOf(event("e1", factualYear = 0)))
        assertTrue(zero is ChronicleResult.Rejected)
        val negative = Contract.build(listOf(event("e1", originalYear = -5)))
        assertTrue(negative is ChronicleResult.Rejected)
    }

    @Test
    fun `事件按主锚年升序成表`() {
        // 红点：排序漏做或按原始输入顺序保留，行序断言会红。
        val outcome = Contract.build(
            listOf(
                event("e3", factualYear = 630),
                event("e1", factualYear = 627),
                event("e2", factualYear = 629),
            ),
        )
        val table = outcome as ChronicleResult.Tabulated
        assertEquals(listOf(627, 629, 630), table.events.map { it.year })
        assertEquals(627, table.span.lower)
        assertEquals(630, table.span.upper)
    }

    @Test
    fun `原著与史实冲突并列两种年份`() {
        // 红点：冲突被静默择一、或冲突清单漏记，Conflicted 类型与双年份断言会红。
        val outcome = Contract.build(
            listOf(event("e1", originalYear = 627, factualYear = 630)),
        )
        val conflicted = outcome as ChronicleResult.Conflicted
        assertEquals(1, conflicted.conflicts.size)
        val conflict = conflicted.conflicts.first()
        assertEquals(627, conflict.originalYear)
        assertEquals(630, conflict.factualYear)
        assertTrue(conflicted.events.first().conflict)
        assertEquals(627, conflicted.events.first().originalYear)
        assertEquals(630, conflicted.events.first().factualYear)
    }

    @Test
    fun `缺年份按前后邻接事件夹区间估计`() {
        // 红点：缺年份留空、填定值、或区间端点算错，Estimated 类型与 628..629 断言会红。
        val outcome = Contract.build(
            listOf(
                event("e1", factualYear = 627),
                event("e2"),
                event("e3", factualYear = 630),
            ),
        )
        val estimated = outcome as ChronicleResult.Estimated
        assertEquals(1, estimated.estimated.size)
        val estimate = estimated.estimated.first()
        assertEquals("e2", estimate.id)
        assertEquals(628, estimate.range.lower)
        assertEquals(629, estimate.range.upper)
        val row = estimated.events.first { it.id == "e2" }
        assertTrue(row.estimated)
        assertFalse(row.conflict)
    }

    @Test
    fun `缺年份过半落数据不足态`() {
        // 红点：过半缺失仍强行夹估计，InsufficientData 类型断言会红。
        val outcome = Contract.build(
            listOf(
                event("e1", factualYear = 627),
                event("e2"),
                event("e3"),
            ),
        )
        assertTrue(outcome is ChronicleResult.InsufficientData)
    }

    @Test
    fun `同年在位帝王按年号区间标注`() {
        // 红点：在位区间查错或回退 null，reign 断言会红。
        val outcome = Contract.build(listOf(event("e1", factualYear = 627)))
        val table = outcome as ChronicleResult.Tabulated
        assertEquals("唐太宗 李世民", table.events.first().reign)
    }

    @Test
    fun `同输入两次编制结果确定性一致`() {
        // 红点：排序含不稳定次序、或估计锚年随遍历序漂移，两次结果相等断言会红。
        val events = listOf(
            event("e3", factualYear = 630),
            event("e1", factualYear = 627),
            event("e2", originalYear = 628),
        )
        val first = Contract.build(events)
        val second = Contract.build(events)
        assertEquals(first, second)
    }

    @Test
    fun `未登记年号落拒绝态`() {
        // 红点：年号表查不到时回退 null 年或猜朝代，Rejected 类型断言会红。
        val outcome = Contract.build(listOf(event("e1", era = "永乐", eraYear = 1)))
        assertTrue(outcome is ChronicleResult.Rejected)
        assertNull(Contract.eraToYear("永乐", 1))
    }

    @Test
    fun `序年小于元年或年号缺序年落拒绝态`() {
        // 红点：改元无元年被当成元年、或成对闸门放开，Rejected 类型断言会红。
        val zeroYear = Contract.build(listOf(event("e1", era = "贞观", eraYear = 0)))
        assertTrue(zeroYear is ChronicleResult.Rejected)
        val missingYear = Contract.build(listOf(event("e1", era = "贞观", eraYear = null)))
        assertTrue(missingYear is ChronicleResult.Rejected)
    }

    @Test
    fun `空事件表落数据不足态`() {
        // 红点：空表落成空成表或空估计，InsufficientData 类型断言会红。
        val outcome = Contract.build(emptyList())
        assertTrue(outcome is ChronicleResult.InsufficientData)
    }

    @Test
    fun `估计行锚年取区间中位偏下不冒充定值`() {
        // 红点：估计锚年取端点 / 中位偏上，或 estimated 标志漏置，628 与标志断言会红。
        val outcome = Contract.build(
            listOf(
                event("e1", factualYear = 627),
                event("e2"),
                event("e3", factualYear = 631),
            ),
        )
        val estimated = outcome as ChronicleResult.Estimated
        val row = estimated.events.first { it.id == "e2" }
        assertEquals(629, row.year)
        assertTrue(row.estimated)
    }
}
