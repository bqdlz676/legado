package io.legado.app.core.datamigrate

import io.legado.app.core.datamigrate.model.NetworkKind
import io.legado.app.core.datamigrate.model.SourceEntry
import io.legado.app.core.datamigrate.model.SourceSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 迁移流程单测：暂停恢复保留断点、中断后续传、失败回滚保留源、源损坏不覆盖、
 * 重试从断点续、网络策略三档、降级范围说明、空输入坏数据兜底。
 *
 * 纯 JVM，只用 org.junit；每条用例标注「改坏哪条生产规则会让它红」。
 */
class MigrationFlowTest {

    private fun entries(vararg paths: String): List<SourceEntry> =
        paths.map { SourceEntry(it, 100L, 1L) }

    private fun machine(total: Long, source: List<SourceEntry>) =
        MigrationStateMachine(total, SourceSnapshot(source))

    @Test
    fun `暂停恢复后保留已迁字节偏移`() {
        // 改坏：暂停时清空断点 → 恢复后从 0 重迁，本用例红。
        val m = machine(1000L, entries("a.json"))
        m.start()
        m.recordProgress(300L, 0L)
        m.pause()
        m.resume()
        assertEquals(300L, m.migratedBytes)
        m.recordProgress(100L, 1000L)
        assertEquals(400L, m.migratedBytes)
    }

    @Test
    fun `中断后按断点恢复从已迁字节续传`() {
        // 改坏：断点未保存已迁字节 → 恢复后从零开始，本用例红。
        val source = entries("a.json")
        val m = machine(1000L, source)
        m.start()
        m.recordProgress(300L, 0L)
        val checkpoint = m.checkpoint()
        val restored = machine(1000L, source)
        restored.restore(checkpoint)
        restored.recordProgress(100L, 1000L)
        assertEquals(400L, restored.migratedBytes)
    }

    @Test
    fun `暂停断点恢复保留状态与已迁字节`() {
        // 改坏：白名单漏掉 PAUSED，或恢复时清空断点字节 → 本用例红。
        val source = entries("a.json")
        val m = machine(1000L, source)
        m.start()
        m.recordProgress(300L, 0L)
        m.pause()
        val checkpoint = m.checkpoint()
        val restored = machine(1000L, source)
        restored.restore(checkpoint)
        assertEquals(MigrationState.PAUSED, restored.state)
        assertEquals(300L, restored.migratedBytes)
        restored.resume()
        restored.recordProgress(100L, 1000L)
        assertEquals(400L, restored.migratedBytes)
    }

    @Test
    fun `降级断点恢复保留状态与已迁字节`() {
        // 改坏：白名单漏掉 DEGRADED，或恢复时清空断点字节 → 本用例红。
        val source = entries("a.json", "b.json")
        val m = machine(1000L, source)
        m.start()
        m.recordProgress(300L, 0L)
        m.markDegraded(
            listOf(UnmigratedResource("books/1", "红楼梦", stillReadable = false)),
        )
        val checkpoint = m.checkpoint()
        val restored = machine(1000L, source)
        restored.restore(checkpoint)
        assertEquals(MigrationState.DEGRADED, restored.state)
        assertEquals(300L, restored.migratedBytes)
    }

    @Test
    fun `断点状态按白名单恢复：合法态保留、污染终态回落 IDLE`() {
        // 改坏：restore 直接写入任意污染终态，或回落时清空已迁字节 → 本用例红。
        val source = entries("a.json")
        val restorable = setOf(
            MigrationState.PREPARING,
            MigrationState.RUNNING,
            MigrationState.PAUSED,
            MigrationState.DEGRADED,
        )
        MigrationState.values().forEach { state ->
            val restored = machine(1000L, source)
            restored.restore(Checkpoint(migratedBytes = 250L, state = state))
            if (state in restorable) {
                assertEquals(state, restored.state)
            } else {
                assertEquals(MigrationState.IDLE, restored.state)
            }
            assertEquals(250L, restored.migratedBytes)
        }
    }

    @Test
    fun `迁移失败源数据完整回滚保留源`() {
        // 改坏：失败后回滚未按快照核对源数据，或清空源 → 本用例红。
        val source = entries("a.json", "b.json")
        val m = machine(1000L, source)
        m.start()
        m.recordProgress(300L, 0L)
        m.fail(FailureInfo("写入中断", "检查存储后继续", "先读本机存量"))
        val outcome = m.rollback(source)
        assertTrue(outcome is RollbackOutcome.RolledBack)
        assertEquals(MigrationState.ROLLED_BACK, m.state)
    }

    @Test
    fun `源损坏时回滚中止且不覆盖源数据`() {
        // 改坏：源校验不一致仍继续回滚覆盖 → 本用例红。
        val source = entries("a.json")
        val m = machine(1000L, source)
        m.start()
        m.recordProgress(100L, 0L)
        m.fail(FailureInfo("校验失败", "重试迁移", "先读本机存量"))
        val tampered = listOf(SourceEntry("a.json", 999L, 1L))
        val outcome = m.rollback(tampered)
        assertTrue(outcome is RollbackOutcome.SourceCorrupt)
        assertEquals(MigrationState.FAILED, m.state)
    }

    @Test
    fun `失败后重试从断点继续不从头重迁`() {
        // 改坏：重试清空已迁字节 → 本用例红。
        val source = entries("a.json")
        val m = machine(1000L, source)
        m.start()
        m.recordProgress(300L, 0L)
        m.fail(FailureInfo("传输中断", "检查网络后继续", "先读本机存量"))
        m.rollback(source)
        m.retry()
        m.recordProgress(100L, 1000L)
        assertEquals(400L, m.migratedBytes)
    }

    @Test
    fun `同 WiFi 迁移放行且不耗移动流量`() {
        // 改坏：WiFi 被拦或标记耗移动流量 → 本用例红。
        val decision = LocalTransferPolicy.decide(NetworkKind.WIFI)
        assertTrue(decision.allowed)
        assertFalse(decision.usesCellular)
    }

    @Test
    fun `热点直连放行且不耗移动流量`() {
        // 改坏：热点被拦或标记耗移动流量 → 本用例红。
        val decision = LocalTransferPolicy.decide(NetworkKind.HOTSPOT)
        assertTrue(decision.allowed)
        assertFalse(decision.usesCellular)
    }

    @Test
    fun `蜂窝网络拦截自动迁移并给说明`() {
        // 改坏：蜂窝放行自动迁移 → 本用例红。
        val decision = LocalTransferPolicy.decide(NetworkKind.CELLULAR)
        assertFalse(decision.allowed)
        assertTrue(decision.reason.isNotBlank())
    }

    @Test
    fun `网络未知与策略读取失败均按保守口径拦截`() {
        // 改坏：未知链路或策略缺失被放行 → 本用例红。
        assertFalse(LocalTransferPolicy.decide(null).allowed)
        assertFalse(LocalTransferPolicy.decide(NetworkKind.UNKNOWN).allowed)
        assertFalse(LocalTransferPolicy.decide(NetworkKind.WIFI, policyAvailable = false).allowed)
    }

    @Test
    fun `未迁资源降级范围说明非空且分档`() {
        // 改坏：降级文案空白或未分档 → 本用例红。
        val scope = degradeScopeOf(
            listOf(
                UnmigratedResource("books/1", "红楼梦", stillReadable = false),
                UnmigratedResource("books/2", "本地笔记", stillReadable = true),
            ),
        )
        assertTrue(scope.description.isNotBlank())
        assertEquals(1, scope.unavailable.size)
        assertEquals(1, scope.stillReadable.size)
    }

    @Test
    fun `资源全部迁完降级说明为空`() {
        // 改坏：空清单仍出非空降级文案 → 本用例红。
        val scope = degradeScopeOf(emptyList())
        assertEquals("", scope.description)
        assertTrue(scope.unavailable.isEmpty())
        assertTrue(scope.stillReadable.isEmpty())
    }

    @Test
    fun `空输入坏数据不崩`() {
        // 改坏：负字节 / 空清单 / 负采样抛异常 → 本用例红。
        val m = machine(0L, emptyList())
        m.start()
        m.recordProgress(-100L, 0L)
        assertEquals(0L, m.migratedBytes)
        val window = SpeedWindow()
        window.record(-50L, 0L)
        assertEquals(0.0, window.speedBps(0L), 1e-9)
    }
}
