package io.legado.app.core.chronicle

import io.legado.app.core.chronicle.JieqiSolverContract.Contract
import io.legado.app.core.chronicle.JieqiSolverContract.JieqiOutcome
import io.legado.app.core.chronicle.JieqiSolverContract.JieqiSnapshot
import io.legado.app.core.chronicle.JieqiSolverContract.SnapRequest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [JieqiSolverContract] 定气计算 + 时区换日 + 节气盘吸附单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：黄经 15° 定气、立春 315° 起锚、交节时刻低精度近似（±1 天容差）、
 * 时区偏移只换日不改天文相位、吸附档按半径判成功、一期 24 初候；每条用例标注「改坏哪条
 * 生产规则会让它红」。历书锚点为 2026 年紫金山天文台 / 香港天文台公布时刻（UTC），
 * 低精度公式不背钟点精度，只按切片-27 冲突 5 的一日容差断言。
 */
class JieqiSolverTest {

    /** 吸附默认档：半径 3°，覆盖近刻度区；边界用例另行构造。 */
    private val defaultSnap = SnapRequest(enabled = true, radiusDeg = 3.0)

    /** 取常态结论快照；非 Resolved 直接失败，避免把数据不足结论当基线用。 */
    private fun resolved(
        utcMillis: Long,
        zoneOffsetMinutes: Int = 480,
        followLocalDay: Boolean = true,
        snap: SnapRequest = defaultSnap,
    ): JieqiSnapshot {
        val outcome = Contract.solve(utcMillis, zoneOffsetMinutes, followLocalDay, snap)
        return when (outcome) {
            is JieqiOutcome.Resolved -> outcome.snapshot
            is JieqiOutcome.InsufficientData -> error("期望 Resolved，实得 InsufficientData：${outcome.reason}")
        }
    }

    /** 取数据不足结论；非 InsufficientData 直接失败。 */
    private fun insufficient(
        utcMillis: Long,
        zoneOffsetMinutes: Int = 480,
        snap: SnapRequest = defaultSnap,
    ): String {
        val outcome = Contract.solve(utcMillis, zoneOffsetMinutes, true, snap)
        return when (outcome) {
            is JieqiOutcome.InsufficientData -> outcome.reason
            is JieqiOutcome.Resolved -> error("期望 InsufficientData，实得 Resolved：${outcome.snapshot.termName}")
        }
    }

    @Test
    fun `立春三日后定位立春序位名称与初候`() {
        // 红点：序位 / 名称锚错，或初候未随节气带出，名称与候名断言会红。
        val s = resolved(1770408120000)
        assertEquals(0, s.termIndex)
        assertEquals("立春", s.termName)
        assertEquals(315.0, s.anchorLongitudeDeg.toDouble(), 1e-9)
        assertEquals("东风解冻", s.houFirst)
        assertTrue(s.houKey.endsWith("00"))
    }

    @Test
    fun `春分定位序位锚角与初候玄鸟至`() {
        // 红点：春分锚角误落 360 而非 0，或候名串到相邻节气，锚角 / 候名断言会红。
        val s = resolved(1774277160000)
        assertEquals(3, s.termIndex)
        assertEquals("春分", s.termName)
        assertEquals(0.0, s.anchorLongitudeDeg.toDouble(), 1e-9)
        assertEquals("玄鸟至", s.houFirst)
    }

    @Test
    fun `夏至定位序位锚角与初候鹿角解`() {
        val s = resolved(1782289500000)
        assertEquals(9, s.termIndex)
        assertEquals("夏至", s.termName)
        assertEquals(90.0, s.anchorLongitudeDeg.toDouble(), 1e-9)
        assertEquals("鹿角解", s.houFirst)
    }

    @Test
    fun `秋分定位序位锚角与初候雷始收声`() {
        val s = resolved(1790381100000)
        assertEquals(15, s.termIndex)
        assertEquals("秋分", s.termName)
        assertEquals(180.0, s.anchorLongitudeDeg.toDouble(), 1e-9)
        assertEquals("雷始收声", s.houFirst)
    }

    @Test
    fun `冬至定位序位锚角与初候蚯蚓结`() {
        val s = resolved(1798145400000)
        assertEquals(21, s.termIndex)
        assertEquals("冬至", s.termName)
        assertEquals(270.0, s.anchorLongitudeDeg.toDouble(), 1e-9)
        assertEquals("蚯蚓结", s.houFirst)
    }

    @Test
    fun `二十四锚角等差十五度且四正二分锚角正确`() {
        // 红点：锚角步长错位、或立春 / 二分二至锚角串位，逐条锚角断言会红。
        assertEquals(24, Contract.TERMS.size)
        for (entry in Contract.TERMS) {
            val expected = ((315.0 + 15.0 * entry.index) % 360.0)
            assertEquals(expected, entry.anchorLongitudeDeg, 1e-9)
        }
        assertEquals(315.0, Contract.TERMS[0].anchorLongitudeDeg.toDouble(), 1e-9)
        assertEquals(0.0, Contract.TERMS[3].anchorLongitudeDeg.toDouble(), 1e-9)
        assertEquals(90.0, Contract.TERMS[9].anchorLongitudeDeg.toDouble(), 1e-9)
        assertEquals(180.0, Contract.TERMS[15].anchorLongitudeDeg.toDouble(), 1e-9)
        assertEquals(270.0, Contract.TERMS[21].anchorLongitudeDeg.toDouble(), 1e-9)
    }

    @Test
    fun `交节时刻对二至二分与立春雨水锚点落在一日容差内`() {
        // 红点：定气反解走错年 / 走错方向，交节时刻会偏出整日容差带。
        // 公布时刻为 2026 历书值（UTC 毫秒）；低精度级数容差 ±1 天（86_400_000 ms）。
        val anchors = listOf(
            0 to 1770148920000L,
            1 to 1771429920000L,
            3 to 1774017960000L,
            9 to 1782030300000L,
            15 to 1790121900000L,
            21 to 1797886200000L,
        )
        val queries = listOf(
            1770408120000L, 1771689120000L, 1774277160000L,
            1782289500000L, 1790381100000L, 1798145400000L,
        )
        val tolerance = 86_400_000.0
        for ((pair, query) in anchors.zip(queries)) {
            val (index, published) = pair
            val s = resolved(query)
            assertEquals(index, s.termIndex)
            assertTrue(
                "交节时刻偏出一日容差：${s.termName} ${s.startUtcMillis} vs $published",
                kotlin.math.abs(s.startUtcMillis - published) <= tolerance,
            )
            assertTrue(s.nextUtcMillis > s.startUtcMillis)
        }
    }

    @Test
    fun `节气内进度落零到一并随时间增长`() {
        // 红点：进度越界 [0,1] 或不随时间推进，区间与大小断言会红。
        val crossing = 1774017960000L
        val early = resolved(crossing + 86_400_000L)
        val late = resolved(crossing + 864_000_000L)
        assertTrue(early.progress01 in 0.0..1.0)
        assertTrue(late.progress01 in 0.0..1.0)
        assertTrue(late.progress01 > early.progress01)
    }

    @Test
    fun `节气盘连续角度落零到三百六十度`() {
        // 红点：连续角度越界或回绕处理成负值，区间断言会红。
        val s = resolved(1774277160000L)
        assertTrue(s.dialDeg in 0.0..360.0)
        val near = resolved(1774277160000L + 3_600_000L)
        assertTrue(kotlin.math.abs(near.dialDeg - s.dialDeg) < 1.0)
    }

    @Test
    fun `交节瞬间吸附开启时落到当前节气刻度`() {
        // 红点：吸附未取最近锚角，或吸附后角度偏离锚角，刻度断言会红。
        val base = resolved(1774277160000L)
        val atAnchor = resolved(base.startUtcMillis)
        assertTrue(atAnchor.snapped)
        assertEquals(base.anchorLongitudeDeg, atAnchor.snappedDeg, 1e-9)
    }

    @Test
    fun `吸附关闭时连续角度原样回落不靠拢刻度`() {
        val s = resolved(1774277160000L, snap = SnapRequest(enabled = false, radiusDeg = 3.0))
        assertFalse(s.snapped)
        assertEquals(s.dialDeg, s.snappedDeg, 1e-9)
    }

    @Test
    fun `吸附半径为零时非刻度点不吸附`() {
        val s = resolved(1774277160000L, snap = SnapRequest(enabled = true, radiusDeg = 0.0))
        assertFalse(s.snapped)
        assertEquals(s.dialDeg, s.snappedDeg, 1e-9)
    }

    @Test
    fun `吸附半径大于半格时最近刻度必吸附`() {
        // 红点：半径过半格仍不吸附，半径口径与半格常量脱节，吸附断言会红。
        val s = resolved(1774277160000L, snap = SnapRequest(enabled = true, radiusDeg = 90.0))
        assertTrue(s.snapped)
        assertTrue(s.snappedDeg % 15.0 == 0.0 || s.snappedDeg == 315.0)
    }

    @Test
    fun `东八区与UTC同一戳本地日标签可区分`() {
        // 红点：偏移未参与换日计算，两个口径给出同一日标签，可区分性断言会红。
        // 2026-03-20 23:30 UTC：东八区已入 03-21，UTC 仍为 03-20。
        val inShanghai = resolved(1774049400000L, zoneOffsetMinutes = 480)
        val inUtc = resolved(1774049400000L, zoneOffsetMinutes = 0)
        assertEquals("2026-03-21", inShanghai.dayLabel)
        assertEquals("2026-03-20", inUtc.dayLabel)
        assertTrue(inShanghai.localDayDiffers)
        assertFalse(inUtc.localDayDiffers)
    }

    @Test
    fun `换日关闭时日标签按UTC口径`() {
        // 红点：关闭本地换日后仍按偏移折日，日标签断言会红。
        val s = resolved(1774049400000L, zoneOffsetMinutes = 480, followLocalDay = false)
        assertEquals("2026-03-20", s.dayLabel)
        assertFalse(s.localDayDiffers)
    }

    @Test
    fun `时区偏移越界落数据不足`() {
        // 红点：偏移被静默夹取到 ±14h，硬伤闸门会失效，结论分支断言会红。
        val reason = insufficient(1774277160000L, zoneOffsetMinutes = 15 * 60)
        assertTrue(reason.contains("时区偏移越界"))
    }

    @Test
    fun `吸附半径为负落数据不足`() {
        val reason = insufficient(1774277160000L, snap = SnapRequest(enabled = true, radiusDeg = -1.0))
        assertTrue(reason.contains("吸附半径非法"))
    }

    @Test
    fun `时间戳为零可受理且结论确定`() {
        // 红点：epoch 零点被当硬伤拒绝，或结论字段不成形，Resolved 与区间断言会红。
        val s = resolved(0L)
        assertTrue(s.termIndex in 0..23)
        assertTrue(s.progress01 in 0.0..1.0)
        assertTrue(s.nextUtcMillis > s.startUtcMillis)
    }

    @Test
    fun `负时间戳可受理且结论确定`() {
        val s = resolved(-1_000_000_000_000L)
        assertTrue(s.termIndex in 0..23)
        assertTrue(s.dialDeg in 0.0..360.0)
    }

    @Test
    fun `二一零零年后时间戳可受理`() {
        val s = resolved(4_102_444_800_000L)
        assertTrue(s.termIndex in 0..23)
        assertTrue(s.progress01 in 0.0..1.0)
    }

    @Test
    fun `大寒到立春跨年回卷不断档`() {
        // 红点：年末大寒之后下一节气未回卷到立春，下一节气名 / 序号断言会红。
        val s = resolved(1768910400000L)
        assertEquals(23, s.termIndex)
        assertEquals("大寒", s.termName)
        val nextEntry = Contract.TERMS[(s.termIndex + 1) % Contract.TERM_COUNT]
        assertEquals("立春", nextEntry.name)
        assertTrue(s.nextUtcMillis > 1768910400000L)
    }

    @Test
    fun `交接瞬间前后一毫秒归属相邻节气`() {
        // 红点：边界毫秒未按模型交节时刻翻转，前后序位断言会红。
        val base = resolved(1774277160000L)
        val before = resolved(base.startUtcMillis - 1L)
        val after = resolved(base.startUtcMillis + 1L)
        assertEquals(base.termIndex, after.termIndex)
        val previous = (base.termIndex - 1 + Contract.TERM_COUNT) % Contract.TERM_COUNT
        assertEquals(previous, before.termIndex)
    }

    @Test
    fun `越量程时间戳落数据不足`() {
        val reason = insufficient(252_455_376_000_001L)
        assertTrue(reason.contains("时间戳越量程"))
    }

    @Test
    fun `非整分钟时间戳不报错且进度确定`() {
        val s = resolved(1774277160_123L)
        assertTrue(s.termIndex in 0..23)
        assertTrue(s.progress01 in 0.0..1.0)
    }

    @Test
    fun `同输入重复求解结果逐字段确定`() {
        // 红点：求解混入时钟 / 随机态，两次结论漂移，逐字段相等断言会红。
        val first = resolved(1774277160000L)
        repeat(10_000) {
            val again = resolved(1774277160000L)
            assertEquals(first.termIndex, again.termIndex)
            assertEquals(first.startUtcMillis, again.startUtcMillis)
            assertEquals(first.nextUtcMillis, again.nextUtcMillis)
            assertEquals(first.progress01, again.progress01, 1e-12)
            assertEquals(first.dialDeg, again.dialDeg, 1e-12)
        }
    }

    @Test
    fun `二十四初候名非空且文案键互不重复`() {
        // 红点：初候空缺或文案键撞键，展示层无法回源候名，非空 / 唯一性断言会红。
        val keys = Contract.TERMS.map { it.houKey }
        assertEquals(24, keys.distinct().size)
        assertTrue(Contract.TERMS.all { it.houFirst.isNotBlank() })
    }
}
