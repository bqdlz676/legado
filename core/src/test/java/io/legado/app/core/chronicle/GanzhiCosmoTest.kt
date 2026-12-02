package io.legado.app.core.chronicle

import io.legado.app.core.chronicle.GanzhiCosmoContract.Contract
import io.legado.app.core.chronicle.GanzhiCosmoContract.Element
import io.legado.app.core.chronicle.GanzhiCosmoContract.GuaqiResult
import io.legado.app.core.chronicle.GanzhiCosmoContract.HourGanzhiResult
import io.legado.app.core.chronicle.GanzhiCosmoContract.MonthJianResult
import io.legado.app.core.chronicle.GanzhiCosmoContract.Relation
import io.legado.app.core.chronicle.GanzhiCosmoContract.WuxingResult
import io.legado.app.core.chronicle.GanzhiCosmoContract.ZiMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [GanzhiCosmoContract] 月建 / 时干支 / 五行生克 / 卦气单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：正月建寅、五鼠遁起子时、冲突 8 单字不命中、十二消息卦
 * 半开区间归属；每条用例标注「改坏哪条生产规则会让它红」。
 */
class GanzhiCosmoTest {

    // ---------- 月建 ----------

    @Test
    fun `立春后正月建寅`() {
        // 红点：节后建支表错位，2 月已过节令仍归丑而非寅，断言会红。
        val out = Contract.monthJian(month = 2, pastJieqi = true) as MonthJianResult.Resolved
        assertEquals("寅", out.branch)
        assertFalse(out.leapMonth)
    }

    @Test
    fun `二月未过节令仍建丑`() {
        // 红点：节前建支表错位，未过惊蛰归寅而非丑，断言会红。
        val out = Contract.monthJian(month = 2, pastJieqi = false) as MonthJianResult.Resolved
        assertEquals("丑", out.branch)
    }

    @Test
    fun `大雪后子月建子未过则建亥`() {
        // 红点：年末交界两表错位，12 月节前后建支对调，断言会红。
        val past = Contract.monthJian(month = 12, pastJieqi = true) as MonthJianResult.Resolved
        assertEquals("子", past.branch)
        val before = Contract.monthJian(month = 12, pastJieqi = false) as MonthJianResult.Resolved
        assertEquals("亥", before.branch)
    }

    @Test
    fun `月份越界落拒绝不夹取`() {
        // 红点：越界闸门缺失，0 / 13 月被就近归到默认地支而非拒绝。
        val low = Contract.monthJian(month = 0, pastJieqi = true)
        assertTrue(low is MonthJianResult.Rejected)
        val high = Contract.monthJian(month = 13, pastJieqi = false)
        assertTrue(high is MonthJianResult.Rejected)
    }

    @Test
    fun `闰月注记承前一常月`() {
        // 红点：闰月标记未透传，或注记丢掉「承前月」口径，断言会红。
        val out = Contract.monthJian(month = 3, pastJieqi = true, leapMonth = true) as MonthJianResult.Resolved
        assertEquals("卯", out.branch)
        assertTrue(out.leapMonth)
        assertTrue(out.note.contains("闰月"))
        assertTrue(out.note.contains("承前一常月"))
    }

    // ---------- 时干支（五鼠遁） ----------

    @Test
    fun `甲日子时起甲子`() {
        // 红点：起子时干映射错位，甲日子时不归甲子。
        val early = Contract.hourGanzhi(hour = 0, dayGanzhi = "甲子") as HourGanzhiResult.Resolved
        assertEquals("甲子", early.ganzhi)
        assertEquals("子", early.branch)
        assertEquals(0, early.shichenIndex)
        val night = Contract.hourGanzhi(hour = 23, dayGanzhi = "甲") as HourGanzhiResult.Resolved
        assertEquals("甲子", night.ganzhi)
    }

    @Test
    fun `甲日丑时为乙丑`() {
        // 红点：时辰支序或时干顺排错位，丑时干支对不上。
        val out = Contract.hourGanzhi(hour = 1, dayGanzhi = "甲") as HourGanzhiResult.Resolved
        assertEquals("乙丑", out.ganzhi)
        assertEquals("丑", out.branch)
    }

    @Test
    fun `乙日子时起丙子`() {
        // 红点：乙庚起丙子映射错位，断言会红。
        val out = Contract.hourGanzhi(hour = 0, dayGanzhi = "乙") as HourGanzhiResult.Resolved
        assertEquals("丙子", out.ganzhi)
    }

    @Test
    fun `丙日午时为甲午`() {
        // 红点：丙辛起戊子后顺排错位，午时干支对不上。
        val out = Contract.hourGanzhi(hour = 11, dayGanzhi = "丙") as HourGanzhiResult.Resolved
        assertEquals("甲午", out.ganzhi)
        assertEquals("午", out.branch)
    }

    @Test
    fun `时辰越界落拒绝`() {
        // 红点：时辰闸门缺失，-1 / 24 点被就近归时辰而非拒绝。
        assertTrue(Contract.hourGanzhi(hour = -1, dayGanzhi = "甲") is HourGanzhiResult.Rejected)
        assertTrue(Contract.hourGanzhi(hour = 24, dayGanzhi = "甲") is HourGanzhiResult.Rejected)
    }

    @Test
    fun `日干未知落拒绝不默认取甲`() {
        // 红点：未知天干被静默回退甲（既有展示层旧口径），本层须显式拒绝。
        assertTrue(Contract.hourGanzhi(hour = 0, dayGanzhi = "") is HourGanzhiResult.Rejected)
        val bad = Contract.hourGanzhi(hour = 0, dayGanzhi = "X子")
        assertTrue(bad is HourGanzhiResult.Rejected)
    }

    @Test
    fun `夜子时两种跨日口径注记不同`() {
        // 红点：口径注记随 ZiMode 切换丢失，两模式注记相同即红。
        val next = Contract.hourGanzhi(hour = 23, dayGanzhi = "甲", mode = ZiMode.NEXT_DAY)
            as HourGanzhiResult.Resolved
        assertTrue(next.note.contains("次日"))
        val same = Contract.hourGanzhi(hour = 23, dayGanzhi = "甲", mode = ZiMode.SAME_DAY)
            as HourGanzhiResult.Resolved
        assertTrue(same.note.contains("当日"))
        assertEquals(ZiMode.NEXT_DAY, next.mode)
    }

    // ---------- 五行归属 ----------

    @Test
    fun `天干五行归属逐字`() {
        // 红点：天干五行表错位，任一干支字归属断言会红。
        assertEquals(Element.WOOD, (Contract.elementOfGanzhiChar("甲") as WuxingResult.Resolved).element)
        assertEquals(Element.FIRE, (Contract.elementOfGanzhiChar("丙") as WuxingResult.Resolved).element)
        assertEquals(Element.EARTH, (Contract.elementOfGanzhiChar("戊") as WuxingResult.Resolved).element)
        assertEquals(Element.METAL, (Contract.elementOfGanzhiChar("庚") as WuxingResult.Resolved).element)
        assertEquals(Element.WATER, (Contract.elementOfGanzhiChar("壬") as WuxingResult.Resolved).element)
    }

    @Test
    fun `地支五行归属逐字`() {
        // 红点：地支五行表错位，辰戌丑未土等分属错行即红。
        assertEquals(Element.WOOD, (Contract.elementOfGanzhiChar("寅") as WuxingResult.Resolved).element)
        assertEquals(Element.FIRE, (Contract.elementOfGanzhiChar("午") as WuxingResult.Resolved).element)
        assertEquals(Element.EARTH, (Contract.elementOfGanzhiChar("丑") as WuxingResult.Resolved).element)
        assertEquals(Element.METAL, (Contract.elementOfGanzhiChar("酉") as WuxingResult.Resolved).element)
        assertEquals(Element.WATER, (Contract.elementOfGanzhiChar("子") as WuxingResult.Resolved).element)
    }

    @Test
    fun `多字词白名单命中五行`() {
        // 红点：白名单映射错位，德行短语归错行即红；来源须标 WORD。
        val quzhi = Contract.elementOfWord("曲直") as WuxingResult.Resolved
        assertEquals(Element.WOOD, quzhi.element)
        assertEquals(GanzhiCosmoContract.SourceKind.WORD, quzhi.source)
        assertEquals(Element.FIRE, (Contract.elementOfWord("炎上") as WuxingResult.Resolved).element)
        assertEquals(Element.EARTH, (Contract.elementOfWord("稼穑") as WuxingResult.Resolved).element)
        assertEquals(Element.METAL, (Contract.elementOfWord("从革") as WuxingResult.Resolved).element)
        assertEquals(Element.WATER, (Contract.elementOfWord("润下") as WuxingResult.Resolved).element)
    }

    @Test
    fun `五行单字按冲突八不命中`() {
        // 红点：单字门失守，木火土金水被当成五行词命中即红（冲突 8 三道门）。
        listOf("木", "火", "土", "金", "水").forEach { ch ->
            assertTrue("单字 $ch 应未命中", Contract.elementOfWord(ch) is WuxingResult.Missed)
        }
    }

    @Test
    fun `五行总名落总名分支不归单行`() {
        // 红点：总名词被误归某一行，或落到未命中，断言会红。
        val out = Contract.elementOfWord("五行")
        assertTrue(out is WuxingResult.GenericWord)
        assertEquals("五行", (out as WuxingResult.GenericWord).token)
    }

    @Test
    fun `白名单外词未命中不臆断`() {
        // 红点：自由词被宽松匹配到某一行，Missed 分支失守即红。
        assertTrue(Contract.elementOfWord("河水") is WuxingResult.Missed)
        assertTrue(Contract.elementOfWord("") is WuxingResult.Missed)
    }

    @Test
    fun `干支字入口拒绝多字词`() {
        // 红点：两个入口职责串线，多字词被干支字入口收下即红。
        assertTrue(Contract.elementOfGanzhiChar("曲直") is WuxingResult.Missed)
    }

    // ---------- 五行生克 ----------

    @Test
    fun `相生五环逐对成立`() {
        // 红点：相生环错位，任一相邻对不判 SHENG 即红。
        assertEquals(Relation.SHENG, Contract.relation(Element.WOOD, Element.FIRE))
        assertEquals(Relation.SHENG, Contract.relation(Element.FIRE, Element.EARTH))
        assertEquals(Relation.SHENG, Contract.relation(Element.EARTH, Element.METAL))
        assertEquals(Relation.SHENG, Contract.relation(Element.METAL, Element.WATER))
        assertEquals(Relation.SHENG, Contract.relation(Element.WATER, Element.WOOD))
    }

    @Test
    fun `相克五环逐对成立`() {
        // 红点：相克环错位，任一相胜对不判 KE 即红。
        assertEquals(Relation.KE, Contract.relation(Element.WOOD, Element.EARTH))
        assertEquals(Relation.KE, Contract.relation(Element.EARTH, Element.WATER))
        assertEquals(Relation.KE, Contract.relation(Element.WATER, Element.FIRE))
        assertEquals(Relation.KE, Contract.relation(Element.FIRE, Element.METAL))
        assertEquals(Relation.KE, Contract.relation(Element.METAL, Element.WOOD))
    }

    @Test
    fun `同类与无关系判定`() {
        // 红点：同类误判生克；木对水既不相生亦不相克，须落无关系。
        assertEquals(Relation.SAME, Contract.relation(Element.WOOD, Element.WOOD))
        assertEquals(Relation.NONE, Contract.relation(Element.WOOD, Element.WATER))
    }

    // ---------- 卦气 ----------

    @Test
    fun `冬至后复卦一阳生于下`() {
        // 红点：复卦爻位表错位，阳爻数或初爻断言会红。
        val out = Contract.guaqi(month = 12, day = 25) as GuaqiResult.Resolved
        assertEquals("复", out.guaName)
        assertEquals(1, out.yangCount)
        assertTrue(out.yaoStatus.first())
        assertFalse(out.yaoStatus.last())
    }

    @Test
    fun `立春交界日归泰卦`() {
        // 红点：半开区间交界日归属错位，2/4 不归泰即红。
        val out = Contract.guaqi(month = 2, day = 4) as GuaqiResult.Resolved
        assertEquals("泰", out.guaName)
        assertEquals(3, out.yangCount)
    }

    @Test
    fun `立夏后乾卦六阳`() {
        // 红点：乾卦爻位表错位，六阳计数断言会红。
        val out = Contract.guaqi(month = 5, day = 20) as GuaqiResult.Resolved
        assertEquals("乾", out.guaName)
        assertEquals(6, out.yangCount)
        assertTrue(out.yaoStatus.all { it })
    }

    @Test
    fun `立冬交界日归坤卦六阴`() {
        // 红点：坤卦爻位表错位，六阴计数断言会红。
        val out = Contract.guaqi(month = 11, day = 8) as GuaqiResult.Resolved
        assertEquals("坤", out.guaName)
        assertEquals(0, out.yangCount)
        assertTrue(out.yaoStatus.none { it })
    }

    @Test
    fun `闰日按相邻区间兜底归属并加注记`() {
        // 红点：闰日被表外拒绝，或注记丢掉闰日兜底口径，断言会红。
        val out = Contract.guaqi(month = 2, day = 29) as GuaqiResult.Resolved
        assertEquals("泰", out.guaName)
        assertTrue(out.note.contains("闰日"))
    }

    @Test
    fun `表外日期落拒绝不臆配卦名`() {
        // 红点：日期闸门缺失，越界月日被就近配卦而非拒绝。
        assertTrue(Contract.guaqi(month = 13, day = 1) is GuaqiResult.Rejected)
        assertTrue(Contract.guaqi(month = 1, day = 32) is GuaqiResult.Rejected)
    }

    @Test
    fun `消息卦爻位自下而上连续消长`() {
        // 红点：爻位序（初爻在上位 / 上位在初位）颠倒，消长序列断言会红。
        val fu = Contract.guaqi(month = 12, day = 25) as GuaqiResult.Resolved
        assertEquals(listOf(true, false, false, false, false, false), fu.yaoStatus)
        val qian = Contract.guaqi(month = 5, day = 20) as GuaqiResult.Resolved
        assertEquals(listOf(true, true, true, true, true, true), qian.yaoStatus)
        val kun = Contract.guaqi(month = 11, day = 8) as GuaqiResult.Resolved
        assertEquals(listOf(false, false, false, false, false, false), kun.yaoStatus)
    }
}
