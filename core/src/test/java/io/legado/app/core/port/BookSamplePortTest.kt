package io.legado.app.core.port

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [BookSamplePort] 契约单测（纯 JVM，零平台依赖）。
 *
 * 用测试内私有内存桩实现接口，钉住样本端口的条目口径与参数契约；不锁生产实现。
 * 断言分组：正常 5 条 / 边界 5 条 / 单位与参数顺序 5 条。
 */
class BookSamplePortTest {

    /** 内存桩：登记表即样本列表；可统计调用次数，返回时克隆字节避免外泄内部数组。 */
    private class FakeBookSamplePort : BookSamplePort {
        var registry: List<SampleRef> = emptyList()
        var calls = 0

        override fun samples(): List<SampleRef> {
            calls += 1
            return registry.map { it.copy(bytes = it.bytes.copyOf()) }
        }
    }

    private fun ref(
        id: String,
        title: String,
        bytes: ByteArray,
        fallback: Boolean = false,
    ) = SampleRef(id = id, title = title, bytes = bytes, fallback = fallback)

    // ---- 正常口径 ----

    @Test
    fun `samples returns registered sample ref fields verbatim`() {
        val port = FakeBookSamplePort()
        port.registry = listOf(ref(id = "lunyu", title = "论语集注", bytes = byteArrayOf(1, 2)))
        val out = port.samples()
        assertEquals(1, out.size)
        assertEquals("lunyu", out.first().id)
        assertEquals("论语集注", out.first().title)
    }

    @Test
    fun `samples preserves registry order`() {
        val port = FakeBookSamplePort()
        port.registry = listOf(
            ref(id = "a", title = "甲", bytes = byteArrayOf(1)),
            ref(id = "b", title = "乙", bytes = byteArrayOf(2)),
        )
        assertEquals(listOf("a", "b"), port.samples().map { it.id })
    }

    @Test
    fun `sample bytes are carried verbatim`() {
        val port = FakeBookSamplePort()
        port.registry = listOf(ref(id = "shi", title = "诗经", bytes = byteArrayOf(9, 8, 7)))
        assertArrayEquals(byteArrayOf(9, 8, 7), port.samples().first().bytes)
    }

    @Test
    fun `fallback marker defaults to false`() {
        val port = FakeBookSamplePort()
        port.registry = listOf(ref(id = "c", title = "楚辞", bytes = byteArrayOf(3)))
        assertFalse(port.samples().first().fallback)
    }

    @Test
    fun `fallback sample marker is true`() {
        val port = FakeBookSamplePort()
        port.registry = listOf(ref(id = "chu", title = "楚辞补注", bytes = byteArrayOf(4), fallback = true))
        assertTrue(port.samples().first().fallback)
    }

    // ---- 边界口径 ----

    @Test
    fun `empty registry yields empty list`() {
        val port = FakeBookSamplePort()
        assertTrue(port.samples().isEmpty())
    }

    @Test
    fun `implementation does not invent a sample when registry empty`() {
        val port = FakeBookSamplePort()
        val out = port.samples()
        assertEquals(0, out.size)
        assertEquals(1, port.calls)
    }

    @Test
    fun `returned bytes are a copy not the internal array`() {
        val port = FakeBookSamplePort()
        port.registry = listOf(ref(id = "g", title = "古诗", bytes = byteArrayOf(5, 6)))
        val out = port.samples().first()
        out.bytes[0] = 0
        assertArrayEquals(byteArrayOf(5, 6), port.registry.first().bytes)
    }

    @Test
    fun `repeated calls return deterministic list`() {
        val port = FakeBookSamplePort()
        port.registry = listOf(ref(id = "z", title = "中庸", bytes = byteArrayOf(7)))
        assertEquals(port.samples().map { it.id }, port.samples().map { it.id })
    }

    @Test
    fun `blank title passes through unchanged`() {
        val port = FakeBookSamplePort()
        port.registry = listOf(ref(id = "blank", title = "", bytes = byteArrayOf(1)))
        assertEquals("", port.samples().first().title)
    }

    // ---- 单位与参数顺序 ----

    @Test
    fun `samples takes no arguments`() {
        val port = FakeBookSamplePort()
        port.registry = listOf(ref(id = "o", title = "大学", bytes = byteArrayOf(2)))
        port.samples()
        // 契约：零参方法，不存在目录句柄 / 页码等平台形参。
        assertEquals(1, port.calls)
    }

    @Test
    fun `id is the stable key separate from display title`() {
        val port = FakeBookSamplePort()
        port.registry = listOf(ref(id = "shijing-01", title = "诗经", bytes = byteArrayOf(3)))
        val sample = port.samples().first()
        assertTrue(sample.id != sample.title)
        assertEquals("shijing-01", sample.id)
    }

    @Test
    fun `bytes are raw content not a path or identifier`() {
        val port = FakeBookSamplePort()
        port.registry = listOf(ref(id = "p", title = "篇目", bytes = byteArrayOf(0xAB.toByte())))
        val bytes = port.samples().first().bytes
        assertEquals(1, bytes.size)
        assertEquals(0xAB.toByte(), bytes[0])
    }

    @Test
    fun `fallback flag rides on each ref not a list index`() {
        val port = FakeBookSamplePort()
        port.registry = listOf(
            ref(id = "on", title = "在线目", bytes = byteArrayOf(1), fallback = false),
            ref(id = "off", title = "内置本", bytes = byteArrayOf(2), fallback = true),
        )
        val out = port.samples()
        assertFalse(out[0].fallback)
        assertTrue(out[1].fallback)
    }

    @Test
    fun `constructor field order id title bytes fallback`() {
        // 位置构造：id, title, bytes, fallback；逐字段回读对齐契约顺序。
        val sample = SampleRef("zh", "庄子", byteArrayOf(8, 9), true)
        assertEquals("zh", sample.id)
        assertEquals("庄子", sample.title)
        assertArrayEquals(byteArrayOf(8, 9), sample.bytes)
        assertTrue(sample.fallback)
    }
}
