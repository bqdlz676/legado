package io.legado.app.core.chronicle

import io.legado.app.core.chronicle.LunarMonthCalendarContract.Contract
import io.legado.app.core.chronicle.LunarMonthCalendarContract.MonthOutcome
import io.legado.app.core.chronicle.LunarMonthCalendarContract.QiEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [LunarMonthCalendarContract] 农历月表与闰月推演单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：相邻朔间隔 29 小月 / 30 大月；无中气之月置闰、闰月承前一月；
 * 平年 12 月、闰年 13 月单闰；朔间隔越界、长度不符、双闰、首月置闰显式拒绝；
 * 每条用例标注「改坏哪条生产规则会让它红」。
 */
class LunarMonthCalendarTest {

    /** 朔日基准序数；本层不解释历元起点，只做相邻差与区间归属。 */
    private val base = 100_000L

    /** 按朔间隔序列生成朔日序数表：首朔 [base]，其后逐段累加间隔。 */
    private fun moons(vararg gaps: Int): List<Long> {
        val out = mutableListOf<Long>()
        var cur = base
        out += cur
        gaps.forEach { gap ->
            cur += gap
            out += cur
        }
        return out
    }

    /** 十二中气名（与生产件 [Contract.PRINCIPAL_QI_ORDER] 同位）。 */
    private val qiNames = Contract.PRINCIPAL_QI_ORDER

    /**
     * 平年 12 月夹具：间隔全 30，中气落在本月朔后第 5 日，一一归属。
     * @param qiOffset 中气相对本月朔日的偏移；0 即与朔日重合（校正用例）。
     * @param blankMonth 中气名置空的月次（0 基）；-1 表示不置空。
     */
    private fun normalFixture(qiOffset: Long = 5L, blankMonth: Int = -1): Pair<List<Long>, List<QiEvent>> {
        val gaps = IntArray(Contract.MIN_MONTHS) { Contract.LONG_MONTH_DAYS }
        val newMoons = moons(*gaps.toTypedArray())
        val qi = (0 until Contract.MIN_MONTHS).map { i ->
            val name = if (i == blankMonth) "" else qiNames[i]
            QiEvent(ordinal = newMoons[i] + qiOffset, name = name)
        }
        return newMoons to qi
    }

    /**
     * 闰年 13 月夹具：间隔全 30，[leapIndex]（0 基）月无中气置闰，其余月各归一中气。
     * @param emptyIndices 全部无中气月次（0 基）；双闰 / 首月闰用例传入多个。
     */
    private fun leapFixture(vararg emptyIndices: Int): Pair<List<Long>, List<QiEvent>> {
        val gaps = IntArray(Contract.MAX_MONTHS) { Contract.LONG_MONTH_DAYS }
        val newMoons = moons(*gaps.toTypedArray())
        val empty = emptyIndices.toSet()
        val qi = mutableListOf<QiEvent>()
        var qiCursor = 0
        for (i in 0 until Contract.MAX_MONTHS) {
            if (i in empty) continue
            qi += QiEvent(ordinal = newMoons[i] + 5, name = qiNames[qiCursor])
            qiCursor += 1
        }
        // 闸门按十二中气校验；游标不足时补未收纳中气，悬空归属由降级 / 拒绝分支兜住。
        while (qi.size < Contract.EXPECTED_QI_COUNT) {
            qi += QiEvent(ordinal = newMoons.last() + 100L + qi.size, name = qiNames[qi.size])
        }
        return newMoons to qi
    }

    @Test
    fun `大月朔间隔30天标记为大月`() {
        // 红点：大小月判定错位（30 误判小月）或间隔取值写错，days / isLongMonth 断言会红。
        val (newMoons, qi) = normalFixture()
        val built = Contract.build(newMoons, qi) as MonthOutcome.Built
        assertEquals(Contract.MIN_MONTHS, built.months.size)
        built.months.forEach { month ->
            assertEquals(Contract.LONG_MONTH_DAYS, month.days)
            assertTrue(month.isLongMonth)
        }
    }

    @Test
    fun `小月朔间隔29天标记为小月`() {
        // 红点：29 天间隔误判大月，或小月天数常量取错，断言会红。
        val gaps = IntArray(Contract.MIN_MONTHS) { Contract.SHORT_MONTH_DAYS }
        val newMoons = moons(*gaps.toTypedArray())
        val qi = (0 until Contract.MIN_MONTHS).map { i ->
            QiEvent(ordinal = newMoons[i] + 5, name = qiNames[i])
        }
        val built = Contract.build(newMoons, qi) as MonthOutcome.Built
        built.months.forEach { month ->
            assertEquals(Contract.SHORT_MONTH_DAYS, month.days)
            assertFalse(month.isLongMonth)
        }
    }

    @Test
    fun `无中气之月判定为闰月`() {
        // 红点：置闰判据错位（有中气月被误判闰、或无中气月漏判），isLeap 断言会红。
        val (newMoons, qi) = leapFixture(emptyIndices = intArrayOf(4))
        val built = Contract.build(newMoons, qi) as MonthOutcome.Built
        val leap = built.months.first { it.isLeap }
        assertEquals(5, leap.monthOrdinal)
        assertTrue(leap.isLeap)
    }

    @Test
    fun `闰月序号取前一月月名与月次`() {
        // 红点：闰月承名错位（如承后一月、月次取错），name / leapOf 断言会红。
        val (newMoons, qi) = leapFixture(emptyIndices = intArrayOf(4))
        val built = Contract.build(newMoons, qi) as MonthOutcome.Built
        val leap = built.months.first { it.isLeap }
        assertEquals("闰四月", leap.name)
        assertEquals(4, leap.leapOf)
    }

    @Test
    fun `闰月中气字段留空不作归属`() {
        // 红点：闰月被误挂中气名 / 中气序数，principalQi / qiOrdinal 非空即断言红。
        val (newMoons, qi) = leapFixture(emptyIndices = intArrayOf(4))
        val built = Contract.build(newMoons, qi) as MonthOutcome.Built
        val leap = built.months.first { it.isLeap }
        assertNull(leap.principalQi)
        assertNull(leap.qiOrdinal)
    }

    @Test
    fun `中气按半开区间归属到本月`() {
        // 红点：区间归属错位（中气挂到前 / 后一月），月次与中气名对应断言会红。
        val (newMoons, qi) = normalFixture()
        val built = Contract.build(newMoons, qi) as MonthOutcome.Built
        val first = built.months.first()
        assertEquals("雨水", first.principalQi)
        assertEquals(newMoons[0] + 5, first.qiOrdinal)
        val last = built.months.last()
        assertEquals("大寒", last.principalQi)
    }

    @Test
    fun `平年十二月十二中气确定性成表`() {
        // 红点：平年月数 / 中气数闸门错位，或混入闰月，size 与 isLeap 断言会红。
        val (newMoons, qi) = normalFixture()
        val built = Contract.build(newMoons, qi) as MonthOutcome.Built
        assertEquals(Contract.MIN_MONTHS, built.months.size)
        assertTrue(built.months.none { it.isLeap })
        assertEquals(Contract.EXPECTED_QI_COUNT, built.months.count { it.principalQi != null })
    }

    @Test
    fun `闰年十三月单闰成表`() {
        // 红点：闰年月数闸门错位，或闰月计数判定错误，size / 闰月数断言会红。
        val (newMoons, qi) = leapFixture(emptyIndices = intArrayOf(4))
        val built = Contract.build(newMoons, qi) as MonthOutcome.Built
        assertEquals(Contract.MAX_MONTHS, built.months.size)
        assertEquals(1, built.months.count { it.isLeap })
        assertEquals(Contract.EXPECTED_QI_COUNT, built.months.count { it.principalQi != null })
    }

    @Test
    fun `朔间隔短于29天越界拒绝`() {
        // 红点：越界闸门被静默放行（就近夹取到 29），结果未落 InsufficientData 即断言红。
        val gaps = IntArray(Contract.MIN_MONTHS) { Contract.LONG_MONTH_DAYS }
        gaps[3] = 28
        val newMoons = moons(*gaps.toTypedArray())
        val qi = (0 until Contract.MIN_MONTHS).map { i ->
            QiEvent(ordinal = newMoons[i] + 5, name = qiNames[i])
        }
        val rejected = Contract.build(newMoons, qi) as MonthOutcome.InsufficientData
        assertTrue(rejected.reason.contains("朔间隔越界"))
    }

    @Test
    fun `朔间隔长于30天越界拒绝`() {
        // 红点：31 天间隔被就近夹取成大月，未拒绝即断言红。
        val gaps = IntArray(Contract.MIN_MONTHS) { Contract.LONG_MONTH_DAYS }
        gaps[7] = 31
        val newMoons = moons(*gaps.toTypedArray())
        val qi = (0 until Contract.MIN_MONTHS).map { i ->
            QiEvent(ordinal = newMoons[i] + 5, name = qiNames[i])
        }
        val rejected = Contract.build(newMoons, qi) as MonthOutcome.InsufficientData
        assertTrue(rejected.reason.contains("朔间隔越界"))
    }

    @Test
    fun `中气数量与月表不符拒绝`() {
        // 红点：长度不符闸门被裁剪放行（11 中气硬配 12 月），未拒绝即断言红。
        val (newMoons, _) = normalFixture()
        val shortQi = qiNames.take(Contract.EXPECTED_QI_COUNT - 1).mapIndexed { i, name ->
            QiEvent(ordinal = newMoons[i] + 5, name = name)
        }
        val rejected = Contract.build(newMoons, shortQi) as MonthOutcome.InsufficientData
        assertTrue(rejected.reason.contains("长度不符"))
    }

    @Test
    fun `一年双闰拒绝成表`() {
        // 红点：双闰被静默择一保留，未落 InsufficientData 即断言红。
        val (newMoons, qi) = leapFixture(emptyIndices = intArrayOf(3, 8))
        val rejected = Contract.build(newMoons, qi) as MonthOutcome.InsufficientData
        assertTrue(rejected.reason.contains("双闰"))
    }

    @Test
    fun `首月置闰超界拒绝`() {
        // 红点：首月无前月可承闰名却被成表，未拒绝即断言红。
        val (newMoons, qi) = leapFixture(emptyIndices = intArrayOf(0))
        val rejected = Contract.build(newMoons, qi) as MonthOutcome.InsufficientData
        assertTrue(rejected.reason.contains("闰月超界"))
    }

    @Test
    fun `同一输入两次推演结果确定一致`() {
        // 红点：装配序依赖哈希迭代序或受遍历序漂移，两次月表不等即断言红。
        val (newMoons, qi) = leapFixture(emptyIndices = intArrayOf(4))
        val first = Contract.build(newMoons, qi) as MonthOutcome.Built
        val second = Contract.build(newMoons, qi) as MonthOutcome.Built
        assertEquals(first.months, second.months)
    }

    @Test
    fun `中气名缺失降级保留月表骨架`() {
        // 红点：缺失中气被静默臆补，或整表拒绝；未落 Degraded / 月表缺行即断言红。
        val (newMoons, qi) = normalFixture(blankMonth = 2)
        val degraded = Contract.build(newMoons, qi) as MonthOutcome.Degraded
        assertEquals(Contract.MIN_MONTHS, degraded.months.size)
        assertNull(degraded.months[2].principalQi)
        assertTrue(degraded.reason.contains("中气名缺失"))
    }

    @Test
    fun `中气与朔日重合按半开区间校正成表`() {
        // 红点：边界重合未记校正注记，落 Built 而非 Adjusted，断言会红。
        val (newMoons, qi) = normalFixture(qiOffset = 0L)
        val adjusted = Contract.build(newMoons, qi) as MonthOutcome.Adjusted
        assertEquals(Contract.MIN_MONTHS, adjusted.months.size)
        assertTrue(adjusted.reason.contains("重合"))
    }
}
