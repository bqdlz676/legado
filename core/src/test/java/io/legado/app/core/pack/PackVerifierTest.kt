package io.legado.app.core.pack

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.MessageDigest

/**
 * [PackVerifier] 三道校验单测（纯 JVM，磁盘走内存假实现）。
 *
 * 覆盖：sha 不符删 .part 拒收；字节数不符先于摘要拒收并删 .part；成员缺失拒收；
 * 字节与摘要相符放行。反例口径：摘要对但字节数不符时信字节数，判长度不符。
 */
class PackVerifierTest {

    private fun shaOf(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it) }

    private fun writePart(disk: MemPackDisk, bytes: ByteArray) {
        assertNotNull(disk.openWrite("pack/p1.part")).use { it.write(bytes) }
    }

    @Test
    fun `sha不符 删除part且拒收`() {
        val disk = MemPackDisk()
        val body = "正文内容".toByteArray(Charsets.UTF_8)
        writePart(disk, body)
        val spec = PackSpec("p1", PackTier.P1, body.size.toLong(), "deadbeef",
            listOf("dict/p1.bin"), "1.0", emptyList())

        val result = PackVerifier(disk).checkArchive(spec, "pack/p1.part")

        assertTrue(result is VerifyResult.Failure)
        assertTrue((result as VerifyResult.Failure).reason.contains("sha256 不符"))
        assertFalse("失败后临时件应删除", disk.exists("pack/p1.part"))
    }

    @Test
    fun `字节数不符 先于摘要拒收并删part`() {
        val disk = MemPackDisk()
        val body = "短正文".toByteArray(Charsets.UTF_8)
        writePart(disk, body)
        // 摘要故意按另一串字节算成「正确」，但清单字节数与实测不符：信字节数。
        val other = "另一串更长的正文内容".toByteArray(Charsets.UTF_8)
        val spec = PackSpec("p1", PackTier.P1, other.size.toLong(), shaOf(other),
            listOf("dict/p1.bin"), "1.0", emptyList())

        val result = PackVerifier(disk).checkArchive(spec, "pack/p1.part")

        assertTrue(result is VerifyResult.Failure)
        assertTrue((result as VerifyResult.Failure).reason.contains("字节数不符"))
        assertFalse(disk.exists("pack/p1.part"))
    }

    @Test
    fun `成员缺失 校验失败并删part`() {
        val disk = MemPackDisk()
        writePart(disk, ByteArray(8))
        val spec = PackSpec("p1", PackTier.P1, 8, "x",
            listOf("dict/missing.bin"), "1.0", emptyList())

        val result = PackVerifier(disk).checkMembers(spec, "pack/p1.staging", "pack/p1.part")

        assertTrue(result is VerifyResult.Failure)
        assertTrue((result as VerifyResult.Failure).reason.contains("成员缺失"))
        assertFalse(disk.exists("pack/p1.part"))
    }

    @Test
    fun `字节与摘要相符 校验通过`() {
        val disk = MemPackDisk()
        val body = "通过样本".toByteArray(Charsets.UTF_8)
        writePart(disk, body)
        val spec = PackSpec("p1", PackTier.P1, body.size.toLong(), shaOf(body),
            listOf("dict/p1.bin"), "1.0", emptyList())

        val result = PackVerifier(disk).checkArchive(spec, "pack/p1.part")

        assertTrue(result is VerifyResult.Ok)
        assertTrue(disk.exists("pack/p1.part"))
    }
}
