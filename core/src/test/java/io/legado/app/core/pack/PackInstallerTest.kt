package io.legado.app.core.pack

import io.legado.app.core.port.ClockPort
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * [PackInstaller] 原子落盘单测（纯 JVM，磁盘走内存假实现）。
 *
 * 覆盖：完整链路解包落位并登记索引；校验失败不落正式目录；成员缺失清暂存；
 * 启动期清断电残留 .part / .staging，正式目录保留。
 */
class PackInstallerTest {

    private class FixedClock(private val millis: Long) : ClockPort {
        override fun nowMillis(): Long = millis
    }

    private fun shaOf(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it) }

    private fun buildZip(entries: Map<String, ByteArray>): ByteArray {
        val bos = ByteArrayOutputStream()
        ZipOutputStream(bos).use { zip ->
            for ((name, bytes) in entries) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
        return bos.toByteArray()
    }

    private fun newInstaller(disk: MemPackDisk, store: PackStore): PackInstaller =
        PackInstaller(disk, PackVerifier(disk), store)

    private fun spec(id: String, body: ByteArray, members: List<String>, sha: String? = null) =
        PackSpec(id, PackTier.P1, body.size.toLong(), sha ?: shaOf(body), members, "1.0", emptyList())

    @Test
    fun `完整链路 解包落位正式目录并登记索引`() {
        val disk = MemPackDisk()
        val store = PackStore(disk, FixedClock(1_700_000_000_000L))
        val member = "字典条目".toByteArray(Charsets.UTF_8)
        val archive = buildZip(mapOf("dict/p1.bin" to member))
        requireNotNull(disk.openWrite("pack/p1.part")) { "写入通道不应为空" }.use { it.write(archive) }
        val spec = spec("p1", archive, listOf("dict/p1.bin"))

        val outcome = newInstaller(disk, store).install(spec)

        assertTrue(outcome is InstallOutcome.Done)
        assertTrue("正式目录成员在场", disk.exists("pack/p1/dict/p1.bin"))
        assertFalse("临时件应清除", disk.exists("pack/p1.part"))
        assertFalse("暂存目录应清除", disk.exists("pack/p1.staging"))
        assertTrue(store.isInstalled("p1"))
        assertEquals(member.toList(), requireNotNull(disk.openRead("pack/p1/dict/p1.bin")) { "读取通道不应为空" }.readBytes().toList())
    }

    @Test
    fun `摘要不符 不落正式目录并删临时件`() {
        val disk = MemPackDisk()
        val store = PackStore(disk, FixedClock(1_700_000_000_000L))
        val archive = buildZip(mapOf("dict/p1.bin" to "x".toByteArray()))
        requireNotNull(disk.openWrite("pack/p1.part")) { "写入通道不应为空" }.use { it.write(archive) }
        val spec = spec("p1", archive, listOf("dict/p1.bin"), sha = "wrongsha")

        val outcome = newInstaller(disk, store).install(spec)

        assertTrue(outcome is InstallOutcome.Failed)
        assertFalse("正式目录不得出现", disk.exists("pack/p1"))
        assertFalse("临时件应删除", disk.exists("pack/p1.part"))
        assertFalse(store.isInstalled("p1"))
    }

    @Test
    fun `成员缺失 清暂存且不落正式目录`() {
        val disk = MemPackDisk()
        val store = PackStore(disk, FixedClock(1_700_000_000_000L))
        val archive = buildZip(mapOf("dict/other.bin" to "y".toByteArray()))
        requireNotNull(disk.openWrite("pack/p1.part")) { "写入通道不应为空" }.use { it.write(archive) }
        val spec = spec("p1", archive, listOf("dict/p1.bin"))

        val outcome = newInstaller(disk, store).install(spec)

        assertTrue(outcome is InstallOutcome.Failed)
        assertFalse(disk.exists("pack/p1"))
        assertFalse(disk.exists("pack/p1.staging"))
    }

    @Test
    fun `启动清理 断电残留part与staging被删正式目录保留`() {
        val disk = MemPackDisk()
        requireNotNull(disk.openWrite("pack/old.part")) { "写入通道不应为空" }.use { it.write(ByteArray(10)) }
        requireNotNull(disk.openWrite("pack/old.staging/member.txt")) { "写入通道不应为空" }.use { it.write("残留".toByteArray()) }
        requireNotNull(disk.openWrite("pack/keep/member.txt")) { "写入通道不应为空" }.use { it.write("正式".toByteArray()) }
        val store = PackStore(disk, FixedClock(1_700_000_000_000L))

        val cleaned = newInstaller(disk, store).cleanupOrphans()

        assertTrue(cleaned.contains("old.part"))
        assertTrue(cleaned.contains("old.staging"))
        assertFalse(disk.exists("pack/old.part"))
        assertFalse(disk.exists("pack/old.staging"))
        assertTrue("正式目录必须保留", disk.exists("pack/keep/member.txt"))
    }
}
