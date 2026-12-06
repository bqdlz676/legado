package io.legado.app.core.settings

import io.legado.app.core.settings.sync.ConflictResolver
import io.legado.app.core.settings.sync.ConflictStrategy
import io.legado.app.core.settings.sync.SyncEnvelope
import io.legado.app.core.settings.sync.SyncPlanner
import io.legado.app.core.settings.sync.SyncStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 同步层单测（纯 JVM，只用 org.junit，禁 kotlin.test）。
 * 覆盖：NewerWins 时间相等比版本、Merge 逐键、plan 不含相同值、冲突键与冲突计数、stats 结合律。
 */
class SettingsSyncTest {

    private fun envelope(
        deviceId: String,
        version: Long,
        values: Map<String, String>,
        updatedAtMs: Long,
    ) = SyncEnvelope(deviceId = deviceId, version = version, values = values, updatedAtMs = updatedAtMs)

    @Test
    fun `NewerWins 取时刻更晚的远端`() {
        val local = envelope("dev-a", 1, mapOf("k" to "l"), 100L)
        val remote = envelope("dev-b", 1, mapOf("k" to "r"), 200L)
        val winner = ConflictResolver.resolve(local, remote, ConflictStrategy.NewerWins)
        assertEquals("dev-b", winner.deviceId)
    }

    @Test
    fun `NewerWins 取时刻更晚的本机`() {
        val local = envelope("dev-a", 1, mapOf("k" to "l"), 300L)
        val remote = envelope("dev-b", 1, mapOf("k" to "r"), 200L)
        val winner = ConflictResolver.resolve(local, remote, ConflictStrategy.NewerWins)
        assertEquals("dev-a", winner.deviceId)
    }

    @Test
    fun `时刻相等时版本号高者胜`() {
        val local = envelope("dev-a", 1, mapOf("k" to "l"), 200L)
        val remote = envelope("dev-b", 5, mapOf("k" to "r"), 200L)
        val winner = ConflictResolver.resolve(local, remote, ConflictStrategy.NewerWins)
        assertEquals("dev-b", winner.deviceId)
    }

    @Test
    fun `时刻与版本都相等时兜底归本机`() {
        val local = envelope("dev-a", 1, mapOf("k" to "l"), 200L)
        val remote = envelope("dev-b", 1, mapOf("k" to "r"), 200L)
        val winner = ConflictResolver.resolve(local, remote, ConflictStrategy.NewerWins)
        assertEquals("dev-a", winner.deviceId)
    }

    @Test
    fun `ThisDeviceWins 即便远端更新也保留本机`() {
        val local = envelope("dev-a", 1, mapOf("k" to "l"), 100L)
        val remote = envelope("dev-b", 9, mapOf("k" to "r"), 900L)
        val winner = ConflictResolver.resolve(local, remote, ConflictStrategy.ThisDeviceWins)
        assertEquals("dev-a", winner.deviceId)
    }

    @Test
    fun `Merge 保留本机独有键`() {
        val local = envelope("dev-a", 1, mapOf("localOnly" to "l"), 100L)
        val remote = envelope("dev-b", 1, emptyMap(), 100L)
        val merged = ConflictResolver.resolve(local, remote, ConflictStrategy.Merge)
        assertEquals("l", merged.values["localOnly"])
    }

    @Test
    fun `Merge 保留远端独有键`() {
        val local = envelope("dev-a", 1, emptyMap(), 100L)
        val remote = envelope("dev-b", 1, mapOf("remoteOnly" to "r"), 100L)
        val merged = ConflictResolver.resolve(local, remote, ConflictStrategy.Merge)
        assertEquals("r", merged.values["remoteOnly"])
    }

    @Test
    fun `Merge 两边相同值原样保留`() {
        val local = envelope("dev-a", 1, mapOf("k" to "same"), 100L)
        val remote = envelope("dev-b", 1, mapOf("k" to "same"), 100L)
        val merged = ConflictResolver.resolve(local, remote, ConflictStrategy.Merge)
        assertEquals("same", merged.values["k"])
    }

    @Test
    fun `Merge 冲突键取较新侧`() {
        val local = envelope("dev-a", 1, mapOf("k" to "l"), 100L)
        val remote = envelope("dev-b", 1, mapOf("k" to "r"), 200L)
        val merged = ConflictResolver.resolve(local, remote, ConflictStrategy.Merge)
        assertEquals("r", merged.values["k"])
    }

    @Test
    fun `冲突键列出两侧都有且值不同的键`() {
        val local = envelope("dev-a", 1, mapOf("x" to "1", "y" to "2"), 100L)
        val remote = envelope("dev-b", 1, mapOf("x" to "9", "z" to "3"), 100L)
        assertEquals(setOf("x"), ConflictResolver.conflictedKeys(local, remote))
    }

    @Test
    fun `相同值与独有键不计入冲突`() {
        val local = envelope("dev-a", 1, mapOf("same" to "v", "onlyLocal" to "l"), 100L)
        val remote = envelope("dev-b", 1, mapOf("same" to "v", "onlyRemote" to "r"), 100L)
        assertTrue(ConflictResolver.conflictedKeys(local, remote).isEmpty())
    }

    @Test
    fun `plan 排除两边值相同的键`() {
        val local = envelope("dev-a", 1, mapOf("same" to "v"), 100L)
        val remote = envelope("dev-b", 1, mapOf("same" to "v"), 100L)
        assertTrue(SyncPlanner.plan(local, remote).isEmpty())
    }

    @Test
    fun `plan 包含本机独有与值不同的键`() {
        val local = envelope("dev-a", 1, mapOf("new" to "1", "changed" to "l"), 100L)
        val remote = envelope("dev-b", 1, mapOf("changed" to "r", "missing" to "x"), 100L)
        assertEquals(listOf("changed", "new"), SyncPlanner.plan(local, remote))
    }

    @Test
    fun `plan 结果按字母序排列`() {
        val local = envelope("dev-a", 1, mapOf("zeta" to "1", "alpha" to "2", "mid" to "3"), 100L)
        val remote = envelope("dev-b", 1, emptyMap(), 100L)
        assertEquals(listOf("alpha", "mid", "zeta"), SyncPlanner.plan(local, remote))
    }

    @Test
    fun `stats 各 bump 只增加对应计数`() {
        val stats = SyncStats.EMPTY.bumpPulled().bumpPushed().bumpPushed().bumpConflicts()
        assertEquals(1, stats.pulled)
        assertEquals(2, stats.pushed)
        assertEquals(1, stats.conflicts)
    }

    @Test
    fun `stats merge 满足结合律`() {
        val a = SyncStats(1, 2, 3)
        val b = SyncStats(4, 5, 6)
        val c = SyncStats(7, 8, 9)
        val left = a.merge(b.merge(c))
        val right = a.merge(b).merge(c)
        assertEquals(left, right)
    }

    @Test
    fun `EMPTY 是 merge 单位元`() {
        val stats = SyncStats(2, 3, 1)
        assertEquals(stats, SyncStats.EMPTY.merge(stats))
        assertEquals(stats, stats.merge(SyncStats.EMPTY))
    }

    @Test
    fun `stats snapshot 返回等价快照`() {
        val stats = SyncStats(2, 3, 1)
        assertEquals(stats, stats.snapshot())
    }
}
