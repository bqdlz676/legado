package io.legado.app.core.host.yarrowstalkform

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 蓍策成卦（form）测试：覆盖正常成爻、边界零值、非法入参、幂等与空态。
 * 每条用例对应 Host 一条校验分支；统计口径只验归类与计数，不涉及占断。
 */
class YarrowstalkFormHostTest {

    private val host = YarrowstalkFormHost()
    private val stats = YarrowstalkFormStats()

    /** 正常三变一爻：归奇九八八，余策二十四除以四得六，归老阴。 */
    @Test
    fun `三变归九八八得老阴`() {
        val input = FormInput(
            totalStalks = 49,
            records = listOf(
                ChangeRecord(24, 25, 1, 9),
                ChangeRecord(20, 20, 1, 8),
                ChangeRecord(16, 16, 1, 8)
            )
        )
        val outcome = host.evaluate(input)
        assertEquals(FormErrorCode.OK, outcome.errorCode)
        assertEquals(1, outcome.yaoList.size)
        assertEquals(6, outcome.yaoList.first().resultingCount)
        assertEquals(YaoKind.OLD_YIN, outcome.yaoList.first().kind)
        assertEquals(1, outcome.oldYinCount)
    }

    /** 归奇五四四，余策三十六除以四得九，归老阳。 */
    @Test
    fun `三变归五四四得老阳`() {
        val input = FormInput(
            totalStalks = 49,
            records = listOf(
                ChangeRecord(24, 25, 1, 5),
                ChangeRecord(20, 20, 1, 4),
                ChangeRecord(16, 16, 1, 4)
            )
        )
        val outcome = host.evaluate(input)
        assertEquals(FormErrorCode.OK, outcome.errorCode)
        assertEquals(YaoKind.OLD_YANG, outcome.yaoList.first().kind)
        assertEquals(1, outcome.oldYangCount)
    }

    /** 归奇九八四，余策二十八除以四得七，归少阳。 */
    @Test
    fun `三变得七归少阳`() {
        val input = FormInput(
            totalStalks = 49,
            records = listOf(
                ChangeRecord(24, 25, 1, 9),
                ChangeRecord(20, 20, 1, 8),
                ChangeRecord(16, 16, 1, 4)
            )
        )
        val outcome = host.evaluate(input)
        assertEquals(FormErrorCode.OK, outcome.errorCode)
        assertEquals(YaoKind.YOUNG_YANG, outcome.yaoList.first().kind)
    }

    /** 归奇五八四，余策三十二除以四得八，归少阴。 */
    @Test
    fun `三变得八归少阴`() {
        val input = FormInput(
            totalStalks = 49,
            records = listOf(
                ChangeRecord(24, 25, 1, 5),
                ChangeRecord(20, 20, 1, 8),
                ChangeRecord(16, 16, 1, 4)
            )
        )
        val outcome = host.evaluate(input)
        assertEquals(FormErrorCode.OK, outcome.errorCode)
        assertEquals(YaoKind.YOUNG_YIN, outcome.yaoList.first().kind)
    }

    /** 边界：根数为零，定格非正错误码，不抛异常。 */
    @Test
    fun `零根数返回非正错误`() {
        val outcome = host.evaluate(FormInput(0, listOf(ChangeRecord(1, 0, 1, 5))))
        assertEquals(FormErrorCode.STALK_NON_POSITIVE, outcome.errorCode)
        assertNotNull(outcome.yaoList)
    }

    /** 边界：根数为负，同样定格非正错误码。 */
    @Test
    fun `负根数返回非正错误`() {
        val outcome = host.evaluate(FormInput(-7, emptyList()))
        assertEquals(FormErrorCode.STALK_NON_POSITIVE, outcome.errorCode)
    }

    /** 空态：归奇序列为空，定格空序列错误。 */
    @Test
    fun `空序列返回空记录错误`() {
        val outcome = host.evaluate(FormInput(49, emptyList()))
        assertEquals(FormErrorCode.RECORD_EMPTY, outcome.errorCode)
        assertTrue(outcome.perChangeRemainders.isEmpty())
    }

    /** 非法入参：分二左右之和与可用策数不符，定格分二错误。 */
    @Test
    fun `分二之和不符返回错误`() {
        val input = FormInput(49, listOf(ChangeRecord(10, 10, 1, 5)))
        val outcome = host.evaluate(input)
        assertEquals(FormErrorCode.DIVIDE_MISMATCH, outcome.errorCode)
    }

    /** 非法入参：挂一取值二越界，定格挂一错误。 */
    @Test
    fun `挂一越界返回错误`() {
        val input = FormInput(49, listOf(ChangeRecord(24, 25, 2, 5)))
        val outcome = host.evaluate(input)
        assertEquals(FormErrorCode.HANG_OUT_OF_RANGE, outcome.errorCode)
    }

    /** 非法入参：初变归奇七不在五九之列，定格归奇错误。 */
    @Test
    fun `归奇越界返回错误`() {
        val input = FormInput(49, listOf(ChangeRecord(24, 25, 1, 7)))
        val outcome = host.evaluate(input)
        assertEquals(FormErrorCode.REMAINDER_OUT_OF_RANGE, outcome.errorCode)
    }

    /** 策数耗尽：小根数叠加归奇后可用策数为负，定格耗尽错误。 */
    @Test
    fun `策数耗尽返回错误`() {
        val input = FormInput(
            totalStalks = 10,
            records = listOf(
                ChangeRecord(5, 5, 1, 9),
                ChangeRecord(1, 0, 1, 8)
            )
        )
        val outcome = host.evaluate(input)
        assertEquals(FormErrorCode.STALK_DEPLETED, outcome.errorCode)
    }

    /** 幂等：同一入参连算两次，错误码与爻明细一致。 */
    @Test
    fun `重复计算结果一致`() {
        val input = FormInput(
            totalStalks = 49,
            records = listOf(
                ChangeRecord(24, 25, 1, 5),
                ChangeRecord(20, 20, 1, 4),
                ChangeRecord(16, 16, 1, 4)
            )
        )
        val first = host.evaluate(input)
        val second = host.evaluate(input)
        assertEquals(first.errorCode, second.errorCode)
        assertEquals(first.yaoList, second.yaoList)
    }

    /** 单变不成爻：不足三变的尾组不计入爻明细，错误码仍为通过。 */
    @Test
    fun `不足三变尾组不计爻`() {
        val input = FormInput(49, listOf(ChangeRecord(24, 25, 1, 5)))
        val outcome = host.evaluate(input)
        assertEquals(FormErrorCode.OK, outcome.errorCode)
        assertTrue(outcome.yaoList.isEmpty())
        assertEquals(1, outcome.perChangeRemainders.size)
    }

    /** 统计层：正常样本老阳老阴比率与计数自洽。 */
    @Test
    fun `统计汇总比率自洽`() {
        val input = FormInput(
            totalStalks = 49,
            records = listOf(
                ChangeRecord(24, 25, 1, 5),
                ChangeRecord(20, 20, 1, 4),
                ChangeRecord(16, 16, 1, 4)
            )
        )
        val statsOutcome = stats.summarize(host.evaluate(input))
        assertEquals(1, statsOutcome.oldYang)
        assertTrue(stats.isCountConsistent(statsOutcome))
    }

    /** 空态统计：错误出参汇总为全零，比率分母按零处理不崩。 */
    @Test
    fun `空态统计全零不崩`() {
        val empty = host.evaluate(FormInput(0, emptyList()))
        val s = stats.summarize(empty)
        assertEquals(0, s.totalChanges)
        assertEquals(0.0, s.oldYangRatio, 1e-9)
        assertTrue(!stats.isOldYaoDominant(s))
    }

    /** 边界：极巨根数配足量分二记录，可正常走完一变不崩。 */
    @Test
    fun `极巨根数单变可算`() {
        val huge = 1_000_000
        val input = FormInput(huge, listOf(ChangeRecord(huge / 2, huge - huge / 2, 1, 9)))
        val outcome = host.evaluate(input)
        assertEquals(FormErrorCode.OK, outcome.errorCode)
        assertNotNull(outcome.yaoDistribution)
    }

    @Test
    fun `定格错误保留此前首变归奇进度`() {
        val input = FormInput(
            totalStalks = 49,
            records = listOf(
                ChangeRecord(24, 25, 1, 5),
                ChangeRecord(10, 10, 1, 4)
            )
        )
        val outcome = host.evaluate(input)
        assertEquals(FormErrorCode.DIVIDE_MISMATCH, outcome.errorCode)
        assertEquals(listOf(5), outcome.perChangeRemainders)
    }

    @Test
    fun `错误态汇总计数与空分布自洽`() {
        val empty = host.evaluate(FormInput(0, emptyList()))
        assertTrue(stats.isCountConsistent(stats.summarize(empty)))
    }

    @Test
    fun `归奇余数跨度等于最大减最小`() {
        val input = FormInput(
            totalStalks = 49,
            records = listOf(
                ChangeRecord(24, 25, 1, 5),
                ChangeRecord(20, 20, 1, 4),
                ChangeRecord(16, 16, 1, 4)
            )
        )
        val s = stats.summarize(host.evaluate(input))
        assertEquals(1, stats.remainderSpread(s))
    }

    @Test
    fun `余数分组不足三变尾组丢弃`() {
        val groups = host.remainderGroups(49, listOf(5, 4, 4, 4))
        assertEquals(1, groups.size)
        assertEquals(1, groups.first().position)
    }

    @Test
    fun `OK 错误码说明非空`() {
        assertTrue(host.describeError(FormErrorCode.OK).isNotBlank())
    }
}
