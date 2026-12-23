package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读计时器纯逻辑单测（交付 6）：内存偏好端口 + 可控时钟，不碰 Android 偏好存储。
 */
class D20ReadingTimerTest {

    private class MemoryPort : D20PrefsPort {
        val values = mutableMapOf<String, Any?>()
        override fun getInt(key: String, def: Int): Int = (values[key] as? Int) ?: def
        override fun getLong(key: String, def: Long): Long = (values[key] as? Long) ?: def
        override fun getString(key: String): String? = values[key] as? String
        override fun putInt(key: String, value: Int) { values[key] = value }
        override fun putLong(key: String, value: Long) { values[key] = value }
        override fun putString(key: String, value: String) { values[key] = value }
    }

    private companion object {
        const val MINUTE_MS: Long = 60_000L
        // 2026-12-07（周一）10:00:00 基准时刻，跨周 / 跨日顺延即可。
        val BASE: Long = java.util.Calendar.getInstance().apply {
            set(2026, java.util.Calendar.DECEMBER, 7, 10, 0, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private fun timer(port: MemoryPort, clock: () -> Long) = D20ReadingTimer(port, clock)

    @Test
    fun `不足一分钟不计入满一分钟累计今日与本周`() {
        val port = MemoryPort()
        var now = BASE
        val timer = timer(port) { now }

        assertFalse(timer.addInterval(30_000L))
        assertEquals(0, timer.todayMinutes())

        assertTrue(timer.addInterval(MINUTE_MS))
        assertEquals(1, timer.todayMinutes())
        assertEquals(1, timer.weekMinutes())
        assertEquals(1, timer.weekDays())
    }

    @Test
    fun `同日重复入账不重复计达标天数`() {
        val port = MemoryPort()
        var now = BASE
        val timer = timer(port) { now }

        timer.addInterval(MINUTE_MS)
        timer.addInterval(MINUTE_MS)
        assertEquals(2, timer.weekMinutes())
        assertEquals(1, timer.weekDays())
    }

    @Test
    fun `跨日清今日桶本周天数去重加一`() {
        val port = MemoryPort()
        var now = BASE
        val timer = timer(port) { now }

        timer.addInterval(MINUTE_MS)
        now += 25L * 60 * 60 * 1000
        timer.addInterval(MINUTE_MS)

        assertEquals(1, timer.todayMinutes())
        assertEquals(2, timer.weekMinutes())
        assertEquals(2, timer.weekDays())
    }

    @Test
    fun `跨周清零周桶重计锚点`() {
        val port = MemoryPort()
        var now = BASE
        val timer = timer(port) { now }

        timer.addInterval(MINUTE_MS)
        assertEquals(1, timer.weekMinutes())

        now += 8L * 24 * 60 * 60 * 1000
        timer.addInterval(MINUTE_MS)
        assertEquals(1, timer.weekMinutes())
        assertEquals(1, timer.weekDays())
    }

    @Test
    fun `目标读写非法夹零进度比值未设置目标回落零`() {
        val port = MemoryPort()
        var now = BASE
        val timer = timer(port) { now }

        timer.setGoals(30, 3)
        val goals = timer.goals()
        assertEquals(30, goals.dailyMinutes)
        assertEquals(3, goals.weeklyDays)

        timer.addInterval(MINUTE_MS * 15)
        assertEquals(0.5f, timer.dailyProgress(), 1e-6f)
        assertEquals(1f / 3f, timer.weeklyProgress(), 1e-6f)

        timer.setGoals(-10, -2)
        assertEquals(0, timer.goals().dailyMinutes)
        assertEquals(0f, timer.dailyProgress(), 1e-6f)
        assertEquals(0f, timer.weeklyProgress(), 1e-6f)
    }

    @Test
    fun `暂停入账后快照落偏好端口`() {
        val port = MemoryPort()
        var now = BASE
        val timer = timer(port) { now }

        timer.start()
        now += MINUTE_MS * 45
        timer.pause()

        assertEquals(45L, port.values[D20PrefKeys.TIMER_TODAY_MINUTES] as? Long)
        assertEquals(45L, port.values[D20PrefKeys.TIMER_WEEK_MINUTES] as? Long)
    }
}
