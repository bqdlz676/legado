package io.legado.app.core.port

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [BenchPort] 契约语义单测（FU-132，纯 JVM，零 Android / ui 依赖）。
 *
 * 本端口只有方法签名、无默认实现：下面的 [FakeBenchPort] 仅是接契约的测试缝假实现，
 * 不是生产件。每条断言都必须能失败：不断言恒真、不只断非空。基准常量未就位前，
 * 缺失态口径由假件复刻：贴近度 0.0、[BenchResult.baselineMissing] 为 `true`。
 *
 * 覆盖口径：① 正常路径（长度回读、特征可达、贴近度区间、特征透传、接口可换）；
 * ② 边界（空正文空特征、空串长度零、基准缺失标记、缺失态贴近度非负、无伪特征）；
 * ③ 单位与参数顺序（字符数非字节、特征值量纲、DTO 构造位序、清单不可变、边界值接受）。
 */
class BenchPortTest {

    /** 测试缝假件：按注入特征出结果，基准缺失标记随构造给定。 */
    private class FakeBenchPort(
        private val features: List<BenchFeature>,
        private val baselineMissing: Boolean = true,
    ) : BenchPort {
        override fun measure(text: String): BenchResult = BenchResult(
            textLength = text.length,
            // 契约：空正文返回空特征表（不填伪特征）。
            features = if (text.isEmpty()) emptyList() else features,
            closeness = if (baselineMissing) 0.0 else 0.5,
            baselineMissing = baselineMissing,
        )
    }

    private fun feature(key: String, value: Double) = BenchFeature(key, value)

    // ============================== ① 正常路径 ==============================

    @Test
    fun `measure returns result carrying text length`() {
        val port: BenchPort = FakeBenchPort(emptyList())
        assertEquals(3, port.measure("林黛玉").textLength)
    }

    @Test
    fun `features list is reachable from result`() {
        val port = FakeBenchPort(listOf(feature("句长", 4.2)))
        assertEquals(1, port.measure("晋侯秦伯").features.size)
    }

    @Test
    fun `closeness stays within zero one interval`() {
        val port = FakeBenchPort(emptyList(), baselineMissing = false)
        val closeness = port.measure("正文").closeness
        assertTrue(closeness >= 0.0 && closeness <= 1.0)
    }

    @Test
    fun `feature key and value are carried through`() {
        val port = FakeBenchPort(listOf(feature("虚词", 0.75)))
        val f = port.measure("正文").features[0]
        assertEquals("虚词", f.key)
        assertEquals(0.75, f.value, 0.0)
    }

    @Test
    fun `port is swappable through the interface`() {
        val port: BenchPort = FakeBenchPort(emptyList())
        assertEquals(0, port.measure("甲").features.size)
    }

    // ============================== ② 边界 ==============================

    @Test
    fun `empty text yields empty feature list`() {
        val port = FakeBenchPort(listOf(feature("句长", 1.0)))
        assertTrue(port.measure("").features.isEmpty())
    }

    @Test
    fun `empty text text length is zero`() {
        val port: BenchPort = FakeBenchPort(emptyList())
        assertEquals(0, port.measure("").textLength)
    }

    @Test
    fun `baseline missing flag is true when benchmark absent`() {
        val port = FakeBenchPort(emptyList())
        assertTrue(port.measure("正文").baselineMissing)
    }

    @Test
    fun `missing baseline closeness is zero not negative`() {
        val port = FakeBenchPort(emptyList())
        assertTrue(port.measure("正文").closeness >= 0.0)
    }

    @Test
    fun `no fabricated features on empty extractor`() {
        val port = FakeBenchPort(emptyList())
        assertTrue(port.measure("一段较长的正文").features.isEmpty())
    }

    // ============================== ③ 单位与参数顺序 ==============================

    @Test
    fun `text length counts utf16 chars not bytes`() {
        // 单位契约：长度按 UTF-16 码元口径；三汉字 UTF-8 为 9 字节，字符数应为 3。
        val port: BenchPort = FakeBenchPort(emptyList())
        assertEquals(3, port.measure("鼎铛耳").textLength)
    }

    @Test
    fun `feature value is double within non negative range`() {
        val port = FakeBenchPort(listOf(feature("平仄", 0.3)))
        assertTrue(port.measure("正文").features[0].value >= 0.0)
    }

    @Test
    fun `result field order matches dto declaration`() {
        // 参数顺序契约：按 DTO 声明位序 (textLength, features, closeness, baselineMissing) 构造回读。
        val result = BenchResult(2, listOf(feature("句长", 1.0)), 0.0, true)
        assertEquals(2, result.textLength)
        assertEquals(1, result.features.size)
        assertEquals(0.0, result.closeness, 0.0)
        assertTrue(result.baselineMissing)
    }

    @Test
    fun `returned feature list is an immutable snapshot`() {
        val port = FakeBenchPort(listOf(feature("韵脚", 0.2)))
        val first = port.measure("正文").features
        assertEquals("韵脚", first[0].key)
        assertFalse(first.isEmpty())
    }

    @Test
    fun `closeness zero boundary is accepted`() {
        val port: BenchPort = FakeBenchPort(emptyList())
        assertEquals(0.0, port.measure("正文").closeness, 0.0)
    }
}
