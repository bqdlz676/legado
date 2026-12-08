package io.legado.app.core.pack

import io.legado.app.core.port.ClockPort
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [PackStore] 已装索引单测（纯 JVM，磁盘走内存假实现，时钟固定注入）。
 *
 * 覆盖：同片重复登记幂等；索引回写后重载一致；成员状态三分；容量预估
 * （已装字节 / 待下字节）；卸载后回落 Missing 且保留可补下标记；畸形索引落空不抛。
 */
class PackStoreTest {

    private class FixedClock(private val millis: Long) : ClockPort {
        override fun nowMillis(): Long = millis
    }

    private fun spec(id: String, members: List<String>, sha: String = "sha-$id", bytes: Long = 1024L) =
        PackSpec(id, PackTier.P1, bytes, sha, members, "1.0", emptyList())

    private fun store(disk: MemPackDisk, vararg specs: PackSpec): PackStore =
        PackStore(disk, FixedClock(1_700_000_000_000L), PackManifest(specs.toList(), null))

    @Test
    fun `重复装同片 幂等保留原落位时刻`() {
        val disk = MemPackDisk()
        val s = store(disk, spec("p1", listOf("dict/p1.bin")))
        val spec = spec("p1", listOf("dict/p1.bin"))

        val first = s.markInstalled(spec)
        val second = s.markInstalled(spec)

        assertEquals("两次登记同一记录", first.packId, second.packId)
        assertEquals("落位时刻不被二次覆盖", first.installedAt, second.installedAt)
        assertEquals("索引只留一条", 1, s.installedIds().size)
    }

    @Test
    fun `索引回写后 新实例重载一致`() {
        val disk = MemPackDisk()
        val manifest = PackManifest(listOf(spec("p1", listOf("dict/p1.bin"), bytes = 2048L)), null)
        val first = PackStore(disk, FixedClock(1_700_000_000_000L), manifest)
        first.markInstalled(spec("p1", listOf("dict/p1.bin"), bytes = 2048L))

        val reloaded = PackStore(disk, FixedClock(1_700_000_000_999L), manifest)
        assertTrue(reloaded.isInstalled("p1"))
        val entry = requireNotNull(reloaded.entryOf("p1")) { "已装条目应可查" }
        assertEquals("sha-p1", entry.sha256)
        assertEquals(2048L, entry.bytes)
        assertEquals(listOf("dict/p1.bin"), entry.memberPaths)
    }

    @Test
    fun `成员状态 在场与缺片可补下与未知三分`() {
        val disk = MemPackDisk()
        val s = store(disk, spec("p1", listOf("dict/p1.bin", "dict/p2.bin")))
        s.markInstalled(spec("p1", listOf("dict/p1.bin", "dict/p2.bin")))
        requireNotNull(disk.openWrite("pack/p1/dict/p1.bin")) { "写通道应可打开" }.use { it.write(ByteArray(4)) }

        assertTrue(s.memberStatus("dict/p1.bin") is MemberStatus.Installed)

        val missing = s.memberStatus("dict/p2.bin")
        assertTrue(missing is MemberStatus.Missing)
        val gap = missing as MemberStatus.Missing
        assertEquals("p1", gap.packId)
        assertTrue(gap.repairable)

        val unknown = s.memberStatus("dict/ghost.bin")
        assertTrue(unknown is MemberStatus.Missing)
        assertNull((unknown as MemberStatus.Missing).packId)
        assertFalse(unknown.repairable)
    }

    @Test
    fun `摘要不同 重复登记覆盖记录`() {
        val disk = MemPackDisk()
        val s = store(disk, spec("p1", listOf("dict/p1.bin"), sha = "v1"))
        s.markInstalled(spec("p1", listOf("dict/p1.bin"), sha = "v1"))
        val updated = s.markInstalled(spec("p1", listOf("dict/p1.bin"), sha = "v2"))

        assertEquals("v2", updated.sha256)
        assertEquals(1, s.installedIds().size)
    }

    @Test
    fun `容量预估 已装字节与待下字节分开求和`() {
        val disk = MemPackDisk()
        val a = spec("a", listOf("dict/a.bin"), bytes = 1000L)
        val b = spec("b", listOf("dict/b.bin"), bytes = 2000L)
        val s = store(disk, a, b)
        s.markInstalled(a)

        assertEquals(1000L, s.installedSizeOf(listOf("a", "b")))
        val selection = PackSelection(chosen = setOf("a", "b"))
        assertEquals("已装的 a 不计待下", 2000L, s.pendingBytes(selection))
    }

    @Test
    fun `卸载后 成员回落Missing且保留可补下标记`() {
        val disk = MemPackDisk()
        val s = store(disk, spec("p1", listOf("dict/p1.bin")))
        s.markInstalled(spec("p1", listOf("dict/p1.bin")))
        requireNotNull(disk.openWrite("pack/p1/dict/p1.bin")) { "写通道应可打开" }.use { it.write(ByteArray(4)) }

        assertTrue(s.uninstall("p1"))
        assertFalse("正式目录应删除", disk.exists("pack/p1/dict/p1.bin"))
        assertFalse(s.isInstalled("p1"))

        val status = s.memberStatus("dict/p1.bin")
        assertTrue(status is MemberStatus.Missing)
        val gap = status as MemberStatus.Missing
        assertEquals("p1", gap.packId)
        assertTrue("卸载后仍可补下", gap.repairable)
    }

    @Test
    fun `畸形索引 回落空索引不抛`() {
        val disk = MemPackDisk()
        requireNotNull(disk.openWrite(PackLayout.INDEX_FILE)) { "索引写通道应可打开" }.use { it.write("{ broken".toByteArray()) }
        val s = store(disk)

        assertTrue(s.installedIds().isEmpty())
        requireNotNull(s.parseError) { "索引解析错误应留痕" }
    }
}
