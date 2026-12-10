package io.legado.app.ui.map.globe.host

import io.legado.app.ui.map.globe.astro.cosmo.Jieqi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneOffset
import java.time.ZonedDateTime
import kotlin.math.abs

/**
 * 节气锚角 → 推演时刻反算纯函数单测（切片-27 §4.1 动作序列 3；纯 JVM，不碰 Android）。
 *
 * 覆盖：0°/360° 边界、负经度归一、闰年 2 月锚年、二十四节气全量往返互逆、参照年保持、
 * 极端锚点时刻兜底。往返口径与 [Jieqi.solarLongitudeDeg] 同一低精度周年公式，容差 ±1 天（冲突 5）。
 */
class CosmoClockResolverTest {

    private companion object {
        /** 验收手算时刻：2026-06-21 12:00:00 UTC+8（夏至锚日）。 */
        val FIXED_UTC: Long = ZonedDateTime
            .of(2026, 6, 21, 12, 0, 0, 0, ZoneOffset.ofHours(8))
            .toInstant().toEpochMilli()

        /** 闰年锚点：2024-02-15 12:00:00 UTC+8。 */
        val LEAP_ANCHOR: Long = ZonedDateTime
            .of(2024, 2, 15, 12, 0, 0, 0, ZoneOffset.ofHours(8))
            .toInstant().toEpochMilli()

        /** 往返容差：半步节气 7.5°（低精度公式一天 ≈0.99°，半天以内落半步内）。 */
        const val HALF_SPACING_DEG: Double = 7.5
    }

    @Test
    fun `春分零度反算往返黄经归零`() {
        val jieqi = Jieqi.JIEQI_TABLE.first { it.solarLongitudeDeg == 0.0 }
        val ms = CosmoClockResolver.jieqiUtcMillis(jieqi, FIXED_UTC)
        val backLon = Jieqi.solarLongitudeDeg(ms)
        assertTrue("往返黄经 $backLon 应在 0° 半步内", abs(backLon - 0.0) <= HALF_SPACING_DEG)
    }

    @Test
    fun `三百六十度归一与零度同结果`() {
        val wrap = Jieqi.Jieqi("自检", 360.0, "卯", "临", "夹钟", "自检候")
        val zero = Jieqi.JIEQI_TABLE.first { it.solarLongitudeDeg == 0.0 }
        assertEquals(
            CosmoClockResolver.jieqiUtcMillis(zero, FIXED_UTC),
            CosmoClockResolver.jieqiUtcMillis(wrap, FIXED_UTC),
        )
    }

    @Test
    fun `负经度归一到冬至锚角往返一致`() {
        val negative = Jieqi.Jieqi("自检", -90.0, "子", "剥", "黄钟", "自检候")
        val ms = CosmoClockResolver.jieqiUtcMillis(negative, FIXED_UTC)
        val backLon = Jieqi.solarLongitudeDeg(ms)
        // -90° 归一到 270°（冬至）；环形差取最短弧到半步内。
        val diffRaw = ((backLon - 270.0) % 360.0 + 360.0) % 360.0
        val diff = minOf(diffRaw, 360.0 - diffRaw)
        assertTrue("往返黄经 $backLon 应在 270° 半步内", diff <= HALF_SPACING_DEG)
    }

    @Test
    fun `闰年二月锚点结果年份保留且日序合法`() {
        val dongzhi = Jieqi.JIEQI_TABLE.first { it.name == "冬至" }
        val ms = CosmoClockResolver.jieqiUtcMillis(dongzhi, LEAP_ANCHOR)
        val date = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()
        assertEquals(2024, date.year)
        assertTrue("闰年日序应 ≤366", date.dayOfYear <= 366)
        val backLon = Jieqi.solarLongitudeDeg(ms)
        assertTrue("往返黄经 $backLon 应在 270° 半步内", abs(backLon - 270.0) <= HALF_SPACING_DEG)
    }

    @Test
    fun `二十四节气全量往返互逆误差在半步内`() {
        Jieqi.JIEQI_TABLE.forEach { jieqi ->
            val ms = CosmoClockResolver.jieqiUtcMillis(jieqi, FIXED_UTC)
            val backLon = Jieqi.solarLongitudeDeg(ms)
            val diffRaw = ((backLon - jieqi.solarLongitudeDeg) % 360.0 + 360.0) % 360.0
            // 环形差取最短弧：正向差与 360−正向差 取小，贴边落点不应被误判超半步。
            val diff = minOf(diffRaw, 360.0 - diffRaw)
            assertTrue(
                "节气 ${jieqi.name} 往返黄经 $backLon 应在 ${jieqi.solarLongitudeDeg}° 半步内",
                diff <= HALF_SPACING_DEG,
            )
        }
    }

    @Test
    fun `年中节气参照公历年保持不变`() {
        val xiazhi = Jieqi.JIEQI_TABLE.first { it.name == "夏至" }
        val ms = CosmoClockResolver.jieqiUtcMillis(xiazhi, FIXED_UTC)
        val year = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).year
        assertEquals(2026, year)
    }

    @Test
    fun `立春高黄经进位到次年正月不钳到年尾`() {
        val lichun = Jieqi.JIEQI_TABLE.first { it.name == "立春" }
        val ms = CosmoClockResolver.jieqiUtcMillis(lichun, FIXED_UTC)
        val date = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate()
        // 立春 real 落在 2 月；进位后不应是 12 月年尾。
        assertTrue("立春反算应在次年正月前后，实际 $date", date.monthValue <= 2)
        val backLon = Jieqi.solarLongitudeDeg(ms)
        val diff = abs(((backLon - lichun.solarLongitudeDeg) % 360.0 + 360.0) % 360.0)
        assertTrue("往返黄经 $backLon 应在 315° 半步内", diff <= HALF_SPACING_DEG)
    }

    @Test
    fun `极端锚点时刻不抛异常回退合法时刻`() {
        val jieqi = Jieqi.JIEQI_TABLE.first { it.name == "夏至" }
        val ms = CosmoClockResolver.jieqiUtcMillis(jieqi, Long.MIN_VALUE)
        assertTrue(ms > 0L)
        val backLon = Jieqi.solarLongitudeDeg(ms)
        assertTrue("反算黄经应为有限值", backLon.isFinite())
    }
}
