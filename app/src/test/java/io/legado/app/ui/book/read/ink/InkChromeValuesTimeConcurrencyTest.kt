package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * `InkChromeValues.formatTime` 并发冒烟用例（离线 JVM，不触 ReadBook / ReadTipConfig /
 * Android，也不依赖系统默认时区与区域）。
 *
 * 背景：W60 改造后格式化器每次取用新建独立实例（D31），构造上不存在跨调用共享可变状态；
 * 本件补一条多线程并发冒烟：多线程同时对同一固定时刻反复取格式化器并输出，结果必须与
 * 单线程口径逐字一致，且不得抛出异常。若后续有人把格式化器改回静态共享字段，本件会在
 * 并发交错下串扰出错乱串或抛 `NumberFormatException` 而变红。
 *
 * 边界：本件是冒烟级并发校验，不等同于压测；线程数与迭代数取离线可快速跑完的小值。
 * 所有用例显式传 [Locale] 与 [TimeZone]，不读 JVM 默认区域 / 默认时区。
 */
class InkChromeValuesTimeConcurrencyTest {

    private val zone: TimeZone = InkChromeValues.zoneOf("Asia/Shanghai")
    private val locale: Locale = Locale.US

    /** 2026-12-10 08:30:00（Asia/Shanghai），固定时刻，不读系统时钟。 */
    private val fixedMs: Long = 1796862600000L

    private val threadCount: Int = 8
    private val iterationsPerThread: Int = 50

    @Test
    fun `多线程并发格式化 同一固定时刻 输出逐字一致且无异常`() {
        assertConcurrentOutput("HH:mm", "08:30")
    }

    @Test
    fun `多线程并发长格式 日期时刻串 输出逐字一致`() {
        assertConcurrentOutput("yyyy/MM/dd HH:mm", "2026/12/10 08:30")
    }

    private fun assertConcurrentOutput(pattern: String, expected: String) {
        val startGate = CountDownLatch(1)
        val doneGate = CountDownLatch(threadCount)
        val failure = AtomicReference<Throwable?>(null)
        val outputs = ConcurrentLinkedQueue<String>()

        val handler = Thread.UncaughtExceptionHandler { _, t ->
            failure.compareAndSet(null, t)
            doneGate.countDown()
        }

        val threads = List(threadCount) {
            Thread {
                startGate.await()
                repeat(iterationsPerThread) {
                    outputs.add(InkChromeValues.formatTime(fixedMs, pattern, locale, zone))
                }
                doneGate.countDown()
            }.apply {
                isDaemon = true
                uncaughtExceptionHandler = handler
            }
        }

        threads.forEach { it.start() }
        startGate.countDown()
        val finished = doneGate.await(10, TimeUnit.SECONDS)
        assertEquals("并发线程应在超时内跑完", true, finished)
        threads.forEach { it.join(1000) }

        assertNull("并发格式化不应抛出异常: ${failure.get()}", failure.get())
        assertEquals(threadCount * iterationsPerThread, outputs.size)
        outputs.forEach { assertEquals(expected, it) }
    }
}
