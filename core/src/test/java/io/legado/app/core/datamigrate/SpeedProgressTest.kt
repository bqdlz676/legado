package io.legado.app.core.datamigrate

import io.legado.app.core.datamigrate.model.SourceEntry
import io.legado.app.core.datamigrate.model.SourceSnapshot
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 进度与速率纯函数单测：总为 0 / 零时间 / 无采样边界不崩，速率口径稳定可断言。
 *
 * 纯 JVM，只用 org.junit；每条用例标注「改坏哪条生产规则会让它红」。
 */
class SpeedProgressTest {

    private fun snapshot(vararg entries: SourceEntry) = SourceSnapshot(entries.toList())

    @Test
    fun `总字节为零时进度分数安全返回零`() {
        // 改坏：总字节为 0 时进度分数除零 → 本用例红。
        val machine = MigrationStateMachine(0L, snapshot())
        assertEquals(0.0, machine.progressFraction, 1e-9)
    }

    @Test
    fun `进度分数按已迁占比计算并封顶一`() {
        // 改坏：占比未按已迁 / 总字节计算，或超 1 未封顶 → 本用例红。
        val machine = MigrationStateMachine(1000L, snapshot())
        machine.start()
        machine.recordProgress(250L, 0L)
        assertEquals(0.25, machine.progressFraction, 1e-9)
        machine.recordProgress(900L, 1000L)
        assertEquals(1.0, machine.progressFraction, 1e-9)
    }

    @Test
    fun `两采样点速率按窗口字节除以秒数稳定可断言`() {
        // 改坏：速率未按窗口累计字节 / 经过秒数计算 → 本用例红。
        val window = SpeedWindow()
        window.record(500L, 0L)
        window.record(500L, 1000L)
        assertEquals(1000.0, window.speedBps(1000L), 1e-9)
    }

    @Test
    fun `同一时间戳采样速率为零不除零`() {
        // 改坏：经过时间为 0 时未兜底 → 本用例红。
        val window = SpeedWindow()
        window.record(1000L, 500L)
        window.record(1000L, 500L)
        assertEquals(0.0, window.speedBps(500L), 1e-9)
    }

    @Test
    fun `无采样速率为零`() {
        // 改坏：无样本时返回非零或抛异常 → 本用例红。
        assertEquals(0.0, SpeedWindow().speedBps(1234L), 1e-9)
    }
}
