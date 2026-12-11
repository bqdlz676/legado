package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 电量折算 + 分钟时钟对齐纯函数单测（离线 JVM，不触 Android / Compose / ReadBook）。
 *
 * 覆盖：level/scale 正常、scale=0、level=-1、超 100 夹取、0/100 边界；
 * [msUntilNextMinute] 整分边界 60_000、59_999 → 1、负数兜底 60_000、半周期偏移。
 */
class InkChromeLiveTest {

    @Test
    fun `电量正常按 level 与 scale 折算百分比`() {
        assertEquals(87, batteryPercentOf(87, 100))
        assertEquals(50, batteryPercentOf(1, 2))
    }

    @Test
    fun `scale 为 0 视为不可用 返回 -1`() {
        assertEquals(-1, batteryPercentOf(50, 0))
    }

    @Test
    fun `level 为负视为不可用 返回 -1`() {
        assertEquals(-1, batteryPercentOf(-1, 100))
    }

    @Test
    fun `折算结果超出 100 夹取到 100`() {
        assertEquals(100, batteryPercentOf(120, 100))
    }

    @Test
    fun `0 与 100 边界原样保留`() {
        assertEquals(0, batteryPercentOf(0, 100))
        assertEquals(100, batteryPercentOf(100, 100))
    }

    @Test
    fun `整分边界距离下一分钟为整周期 60000`() {
        assertEquals(60_000L, msUntilNextMinute(0L))
        assertEquals(60_000L, msUntilNextMinute(60_000L))
    }

    @Test
    fun `距整分前一毫秒 返回 1`() {
        assertEquals(1L, msUntilNextMinute(59_999L))
    }

    @Test
    fun `时间戳为负 兜底整周期 60000`() {
        assertEquals(60_000L, msUntilNextMinute(-1L))
        assertEquals(60_000L, msUntilNextMinute(Long.MIN_VALUE))
    }

    @Test
    fun `整分钟内偏半周期 距离半周期 30000`() {
        assertEquals(30_000L, msUntilNextMinute(30_000L))
    }
}
