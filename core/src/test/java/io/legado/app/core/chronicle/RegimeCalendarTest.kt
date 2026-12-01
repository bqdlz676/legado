package io.legado.app.core.chronicle

import io.legado.app.core.chronicle.RegimeCalendarContract.Contract
import io.legado.app.core.chronicle.RegimeCalendarContract.RegimeEraEntry
import io.legado.app.core.chronicle.RegimeCalendarContract.RegimeResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [RegimeCalendarContract] 政权并行纪年对照单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：年次自元年起重计、并立全部并列不择优、同名年号按政权消歧、
 * 越出区间回传在册跨度、注册表硬伤落数据不足；每条用例标注「改坏哪条生产规则会让它红」。
 */
class RegimeCalendarTest {

    /** 夹具快捷构造条目；默认字段齐全，便于逐条覆盖区间与复用场景。 */
    private fun entry(
        regime: String,
        regimeLabel: String,
        era: String,
        ruler: String,
        firstYear: Int,
        lastYear: Int,
    ): RegimeEraEntry = RegimeEraEntry(
        regime = regime,
        regimeLabel = regimeLabel,
        era = era,
        ruler = ruler,
        firstYear = firstYear,
        lastYear = lastYear,
    )

    @Test
    fun `单政权指定纪年返回年号与年次`() {
        // 红点：年次未折减 1（元年被算成 0）、或区间取错，年号 / 年次断言会红。
        val first = Contract.resolve(220, "wei-cao")
        val resolvedFirst = first as RegimeResult.Resolved
        assertEquals("黄初", resolvedFirst.era.era)
        assertEquals(1, resolvedFirst.era.eraYear)
        assertEquals("wei-cao", resolvedFirst.regime)

        val third = Contract.resolve(222, "wei-cao") as RegimeResult.Resolved
        assertEquals(3, third.era.eraYear)
        assertEquals("魏文帝 曹丕", third.era.ruler)
    }

    @Test
    fun `两政权并立同年并列两条纪年`() {
        // 红点：并立被静默择一、或漏列某政权，Contested 条数与政权清单断言会红。
        val outcome = Contract.resolveAll(221)
        val contested = outcome as RegimeResult.Contested
        assertEquals(2, contested.eras.size)
        assertEquals(setOf("wei-cao", "shu-han"), contested.eras.map { it.regime }.toSet())
        assertEquals("黄初", contested.eras.first { it.regime == "wei-cao" }.era)
        assertEquals("章武", contested.eras.first { it.regime == "shu-han" }.era)
    }

    @Test
    fun `三政权并立同年并列三条纪年`() {
        // 红点：222 年吴已改黄武，漏列东吴即条数断言会红。
        val outcome = Contract.resolveAll(222)
        val contested = outcome as RegimeResult.Contested
        assertEquals(3, contested.eras.size)
        assertEquals(
            listOf("shu-han", "wei-cao", "wu-dong"),
            contested.eras.map { it.regime },
        )
    }

    @Test
    fun `更替年边界归属元年与末年`() {
        // 红点：闭区间被算成开区间、或元年偏移取错，边界年次断言会红。
        val firstYear = Contract.resolve(220, "wei-cao") as RegimeResult.Resolved
        assertEquals(1, firstYear.era.eraYear)
        val lastYear = Contract.resolve(226, "wei-cao") as RegimeResult.Resolved
        assertEquals(7, lastYear.era.eraYear)
        val wuFirst = Contract.resolve(222, "wu-dong") as RegimeResult.Resolved
        assertEquals(1, wuFirst.era.eraYear)
    }

    @Test
    fun `起止区间内按闭区间归属判断`() {
        // 红点：区间端点比较符写反（末年被排除），末年断言会红。
        val shuLast = Contract.resolve(223, "shu-han") as RegimeResult.Resolved
        assertEquals(3, shuLast.era.eraYear)
        val wuLast = Contract.resolve(229, "wu-dong") as RegimeResult.Resolved
        assertEquals(8, wuLast.era.eraYear)
    }

    @Test
    fun `年号复用按政权区分不混`() {
        // 红点：同名「建元」跨政权被合并成一条、或政权键串用，年号 / 政权 / 年次断言会红。
        val jin = Contract.resolve(343, "jin-dong") as RegimeResult.Resolved
        assertEquals("建元", jin.era.era)
        assertEquals("东晋", jin.era.regimeLabel)
        assertEquals(1, jin.era.eraYear)

        val qin = Contract.resolve(365, "qian-qin") as RegimeResult.Resolved
        assertEquals("建元", qin.era.era)
        assertEquals("前秦", qin.era.regimeLabel)
        assertEquals(1, qin.era.eraYear)

        // 两段「甘露」同样分属曹魏与前秦，区间不相交。
        val caoGanlu = Contract.resolve(256, "wei-cao") as RegimeResult.Resolved
        assertEquals("甘露", caoGanlu.era.era)
        val qinGanlu = Contract.resolve(359, "qian-qin") as RegimeResult.Resolved
        assertEquals("甘露", qinGanlu.era.era)
    }

    @Test
    fun `越出在册区间返回跨度不猜归属`() {
        // 红点：越界被回退 null、或猜成邻接政权，Outside 类型与跨度端点断言会红。
        val outcome = Contract.resolve(230, "wu-dong")
        val outside = outcome as RegimeResult.Outside
        assertEquals("wu-dong", outside.regime)
        assertEquals(222, outside.span.lower)
        assertEquals(229, outside.span.upper)
    }

    @Test
    fun `公元年零与负数落数据不足态`() {
        // 红点：≤0 年份被当成合法年入表，InsufficientData 类型断言会红。
        val zero = Contract.resolve(0, "wei-cao")
        assertTrue(zero is RegimeResult.InsufficientData)
        val negative = Contract.resolveAll(-140)
        assertTrue(negative is RegimeResult.InsufficientData)
    }

    @Test
    fun `政权未登记落数据不足态`() {
        // 红点：未登记政权被猜成相邻朝代，InsufficientData 类型断言会红。
        val outcome = Contract.resolve(222, "wei-jin")
        assertTrue(outcome is RegimeResult.InsufficientData)
    }

    @Test
    fun `起止年倒置注册表拒绝入表`() {
        // 红点：倒置闸门放开，倒置条目会被正常求解，InsufficientData 类型断言会红。
        val bad = listOf(
            entry("a-reg", "甲朝", "甲元", "甲帝", 226, 220),
        )
        val outcome = Contract.resolve(222, "a-reg", bad)
        assertTrue(outcome is RegimeResult.InsufficientData)
    }

    @Test
    fun `同政权同区间重复登记拒绝入表`() {
        // 红点：重复条目被去重放行，第二条照常参与归属，InsufficientData 断言会红。
        val dup = entry("b-reg", "乙朝", "乙元", "乙帝", 300, 310)
        val bad = listOf(dup, dup)
        val outcome = Contract.resolveAll(305, bad)
        assertTrue(outcome is RegimeResult.InsufficientData)
    }

    @Test
    fun `同政权区间重叠拒绝入表`() {
        // 红点：同政权两条年号相交未拦，重叠年归属不可判，InsufficientData 断言会红。
        val bad = listOf(
            entry("c-reg", "丙朝", "丙元", "丙帝", 300, 310),
            entry("c-reg", "丙朝", "丁元", "丁帝", 305, 320),
        )
        val outcome = Contract.resolve(306, "c-reg", bad)
        assertTrue(outcome is RegimeResult.InsufficientData)
    }

    @Test
    fun `年号同期跨政权复用拒绝入表`() {
        // 红点：相交两段同名年号被放行，同年归属歧义，InsufficientData 断言会红。
        val bad = listOf(
            entry("d-reg", "丁朝", "同元", "丁帝", 300, 310),
            entry("e-reg", "戊朝", "同元", "戊帝", 305, 315),
        )
        val outcome = Contract.resolveAll(307, bad)
        assertTrue(outcome is RegimeResult.InsufficientData)
    }

    @Test
    fun `空注册表落数据不足态`() {
        // 红点：空表落成空并立清单，InsufficientData 类型断言会红。
        val outcome = Contract.resolveAll(222, emptyList())
        assertTrue(outcome is RegimeResult.InsufficientData)
    }

    @Test
    fun `同输入两次求解确定性一致`() {
        // 红点：并立排序含不稳定次序、或条目随遍历序漂移，两次结果相等断言会红。
        val first = Contract.resolveAll(222)
        val second = Contract.resolveAll(222)
        assertEquals(first, second)
        val singleFirst = Contract.resolve(221, "shu-han")
        val singleSecond = Contract.resolve(221, "shu-han")
        assertEquals(singleFirst, singleSecond)
    }

    @Test
    fun `并立清单按政权标识确定性排序`() {
        // 红点：排序漏做、按注册表原始序保留，政权次序断言会红。
        val contested = Contract.resolveAll(222) as RegimeResult.Contested
        assertEquals(
            listOf("shu-han", "wei-cao", "wu-dong"),
            contested.eras.map { it.regime },
        )
        assertEquals(
            listOf("章武", "黄初", "黄武"),
            contested.eras.map { it.era },
        )
    }

    @Test
    fun `指定政权从并立年中取出单条纪年`() {
        // 红点：指定政权查询被并立清单带偏、或年次算错，Resolved 字段断言会红。
        val outcome = Contract.resolve(221, "shu-han")
        val resolved = outcome as RegimeResult.Resolved
        assertEquals("章武", resolved.era.era)
        assertEquals(1, resolved.era.eraYear)
        assertEquals("蜀汉", resolved.era.regimeLabel)
    }

    @Test
    fun `无在册政权覆盖年份显式带理由不留空白态`() {
        // 红点：无命中回退空清单或 null，InsufficientData 类型断言会红。
        val outcome = Contract.resolveAll(100)
        assertTrue(outcome is RegimeResult.InsufficientData)
        val reason = (outcome as RegimeResult.InsufficientData).reason
        assertTrue(reason.isNotBlank())
    }
}
