package io.legado.app.core.backup.verify.hash

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * hash 包单测：规格自洽、摘要确定性、恒定时间比较、清单去重与重复路径留痕。
 *
 * 纯 JVM，只用 org.junit；每条用例标注「改坏哪条生产规则会让它红」。
 */
class DigestHashTest {

    // —— 规格自洽 ——

    @Test
    fun `SHA256 规格合法且长度 32 字节`() {
        assertTrue(DigestSpec.SHA_256.isValid())
        assertEquals(32, DigestSpec.SHA_256.digestBytes)
    }

    @Test
    fun `MD5 规格合法且长度 16 字节`() {
        assertTrue(DigestSpec.MD5.isValid())
        assertEquals(16, DigestSpec.MD5.digestBytes)
    }

    // —— 摘要计算 ——

    @Test
    fun `已知标准向量 SHA256 相符`() {
        // SHA-256 标准向量：ASCII "abc" 的摘要。
        val expected = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad"
        val actual = DigestCalc.digest(DigestSpec.SHA_256, "abc".toByteArray())
        assertEquals(expected, DigestCalc.toHex(actual))
    }

    @Test
    fun `产出摘要宽度与规格一致`() {
        val digest = DigestCalc.digest(DigestSpec.SHA_256, "Legado".toByteArray())
        assertEquals(32, digest!!.size)
    }

    @Test
    fun `同一输入两次摘要逐位一致`() {
        val first = DigestCalc.digest(DigestSpec.SHA_256, "书甲".toByteArray())
        val second = DigestCalc.digest(DigestSpec.SHA_256, "书甲".toByteArray())
        assertArrayEquals(first, second)
    }

    @Test
    fun `不同输入摘要不同`() {
        val first = DigestCalc.digest(DigestSpec.SHA_256, "书甲".toByteArray())
        val second = DigestCalc.digest(DigestSpec.SHA_256, "书乙".toByteArray())
        assertFalse(first!!.contentEquals(second!!))
    }

    @Test
    fun `空数组摘要非空且宽度合规`() {
        val digest = DigestCalc.digest(DigestSpec.SHA_256, ByteArray(0))
        assertEquals(32, digest!!.size)
    }

    @Test
    fun `算法名为空的规格返回 null 摘要`() {
        val bad = DigestSpec("   ", 32)
        assertNull(DigestCalc.digest(bad, "x".toByteArray()))
    }

    @Test
    fun `长度为零的规格返回 null 摘要`() {
        val bad = DigestSpec("SHA-256", 0)
        assertNull(DigestCalc.digest(bad, "x".toByteArray()))
    }

    // —— 恒定时间比较 ——

    @Test
    fun `摘要一致返回 true`() {
        val bytes = "Legado".toByteArray()
        assertTrue(DigestCompare.constantTimeEquals(bytes, bytes.copyOf()))
    }

    @Test
    fun `长度不等直接 false`() {
        assertFalse(DigestCompare.constantTimeEquals(byteArrayOf(1, 2), byteArrayOf(1)))
    }

    @Test
    fun `同长度不同内容返回 false`() {
        assertFalse(DigestCompare.constantTimeEquals(byteArrayOf(1, 2), byteArrayOf(1, 3)))
    }

    @Test
    fun `两段空数组返回 true`() {
        assertTrue(DigestCompare.constantTimeEquals(ByteArray(0), ByteArray(0)))
    }

    @Test
    fun `任一摘要为 null 返回 false`() {
        assertFalse(DigestCompare.constantTimeEquals(null, byteArrayOf(1)))
        assertFalse(DigestCompare.constantTimeEquals(byteArrayOf(1), null))
    }

    // —— 不可变清单与重复路径 ——

    @Test
    fun `清单登记条数与摘要回查`() {
        val d1 = DigestCalc.digest(DigestSpec.SHA_256, "一".toByteArray())
        val d2 = DigestCalc.digest(DigestSpec.SHA_256, "二".toByteArray())
        val manifest = DigestManifest.build(listOf("books/a" to d1!!, "books/b" to d2!!))
        assertEquals(2, manifest.size())
        assertArrayEquals(d1, manifest.digestOf("books/a"))
        assertArrayEquals(d2, manifest.digestOf("books/b"))
    }

    @Test
    fun `重复路径记入重复集且保留先出现摘要`() {
        val first = DigestCalc.digest(DigestSpec.SHA_256, "先".toByteArray())
        val second = DigestCalc.digest(DigestSpec.SHA_256, "后".toByteArray())
        val manifest = DigestManifest.build(listOf("dup" to first!!, "dup" to second!!))
        assertEquals(1, manifest.size())
        assertTrue(manifest.duplicatePaths.contains("dup"))
        assertArrayEquals(first, manifest.digestOf("dup"))
    }

    @Test
    fun `未登记路径摘要为 null`() {
        val manifest = DigestManifest.build(emptyList())
        assertNull(manifest.digestOf("nope"))
        assertFalse(manifest.contains("nope"))
    }
}
