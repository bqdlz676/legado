package io.legado.app.help

import com.script.ScriptBindings
import io.legado.app.core.port.ClockPort
import io.legado.app.data.entities.BaseSource
import io.legado.app.exception.ConcurrentException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.util.UUID

/**
 * [ConcurrentRateLimiter] 窗口判定的纯 JVM 契约测试（Q-840 时钟收敛）。
 *
 * 口径：注入可进退的固定时钟，绕开真实 sleep，直接断言
 * 「窗口内超额拒绝（带剩余等待毫秒）/ 窗口外放行并重置频次」两条路径。
 * 限流格式 `次数/毫秒`：本单用 `2/1000` = 1000 毫秒窗口内最多 2 次。
 */
class ConcurrentRateLimiterClockTest {

    private class FixedClock(var millis: Long) : ClockPort {
        override fun nowMillis(): Long = millis

        fun advance(delta: Long) {
            millis += delta
        }
    }

    private class TestSource(
        override var concurrentRate: String?,
        private val sourceKey: String,
    ) : BaseSource {
        override var loginUrl: String? = null
        override var loginUi: String? = null
        override var header: String? = null
        override var enabledCookieJar: Boolean? = true
        override var jsLib: String? = null

        override fun getTag() = sourceKey

        override fun getKey() = sourceKey

        override fun getLoginInfo(): String? = null

        override fun putLoginInfo(info: String): Boolean = true

        override fun evalJS(
            jsStr: String,
            bindingsConfig: ScriptBindings.() -> Unit,
        ): Any? = null

        override fun log(msg: Any?): Any? = msg
    }

    @Test
    fun `third call inside the window is rejected with the remaining wait millis`() {
        val clock = FixedClock(1_700_000_000_000L)
        val source = TestSource("2/1000", "reject-${UUID.randomUUID()}")
        val limiter = ConcurrentRateLimiter(source, clock)

        val first = limiter.fetchStart()
        val second = limiter.fetchStart()
        // 首取频次记 1，窗口内第二次自增到 2；落具体频次值，而非仅判非空。
        assertEquals(1, first!!.frequency)
        assertEquals(2, second!!.frequency)

        // 窗口内第 3 次：频次已满 2，应拒绝并返回剩余等待 = 窗口起点 + 1000 - 当前时刻 = 1000。
        val exception = assertThrows(ConcurrentException::class.java) { limiter.fetchStart() }
        assertEquals(1000L, exception.waitTime)
    }

    @Test
    fun `call after the window elapses is admitted and resets the frequency`() {
        val clock = FixedClock(1_700_000_000_000L)
        val source = TestSource("2/1000", "pass-${UUID.randomUUID()}")
        val limiter = ConcurrentRateLimiter(source, clock)

        val first = limiter.fetchStart()
        val second = limiter.fetchStart()
        assertEquals(1, first!!.frequency)
        assertEquals(2, second!!.frequency)
        assertThrows(ConcurrentException::class.java) { limiter.fetchStart() }

        // 时钟前进 1001 毫秒（越过 nextTime = 起点 + 1000）：窗口重置，放行且频次归 1。
        clock.advance(1_001L)
        val afterWindow = limiter.fetchStart()
        assertEquals(1, afterWindow!!.frequency)
    }
}
