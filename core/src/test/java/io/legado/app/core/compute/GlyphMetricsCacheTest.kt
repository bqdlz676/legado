package io.legado.app.core.compute

import io.legado.app.core.compute.GlyphMetricsResult.Evicted
import io.legado.app.core.compute.GlyphMetricsResult.Estimated
import io.legado.app.core.compute.GlyphMetricsResult.InsufficientData
import io.legado.app.core.compute.GlyphMetricsResult.Measured
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [GlyphMetricsCache] 字形宽度度量与缓存契约单测（纯 JVM，只用 org.junit）。
 * 断言回源生产件 KDoc 口径：全角默认 1 格；查表优先、缺表按四类估宽带标记；竖排取字高；
 * 二次查询命中累计命中率；LRU 淘汰后重算不报错；测定优先于估计；非法输入落
 * [InsufficientData]。每条用例标注「改坏哪条生产规则会让它红」。
 */
class GlyphMetricsCacheTest {

    /** 夹具快捷构造缓存：默认容量 4。 */
    private fun cache(capacity: Int = 4) = GlyphMetricsCache(capacity = capacity)

    /** 夹具快捷构造宽度表：默认含 a / b / c 三个半角字，未列入者走类目估宽。 */
    private fun table(): Map<Char, Float> = mapOf('a' to 0.55f, 'b' to 0.5f, 'c' to 0.5f)

    @Test
    fun `全角字默认占一字宽且非估计`() {
        // 红点：全角被按半角类目估窄，或被打上估计标记，宽度 / 标记断言会红。
        val result = cache().measure(
            char = '汉', fontId = "SongTi", fontSizePx = 18f,
            halfWidth = false, vertical = false, widthTable = table(),
        )
        assertTrue(result is Measured)
        val metrics = (result as Measured).metrics
        assertEquals(GlyphMetricsCache.FULL_WIDTH_CELLS, metrics.widthCells, 1e-6f)
        assertEquals(GlyphMetricsCache.FULL_WIDTH_CELLS, metrics.heightCells, 1e-6f)
        assertTrue(!metrics.estimated)
    }

    @Test
    fun `半角字符按宽度表取值`() {
        // 红点：查表值被类目估宽覆盖，或宽度与表值不符，度量值断言会红。
        val result = cache().measure(
            char = 'a', fontId = "SongTi", fontSizePx = 18f,
            halfWidth = true, vertical = false, widthTable = table(),
        )
        assertTrue(result is Measured)
        val metrics = (result as Measured).metrics
        assertEquals(0.55f, metrics.widthCells, 1e-6f)
        assertTrue(!metrics.estimated)
    }

    @Test
    fun `缺表数字按数字类目估宽`() {
        // 红点：数字被按拉丁 / 标点类目估成别的宽度，或未带估计标记，宽度 / 标记 / 原因断言会红。
        val result = cache().measure(
            char = '7', fontId = "SongTi", fontSizePx = 18f,
            halfWidth = true, vertical = false, widthTable = table(),
        )
        assertTrue(result is Estimated)
        val estimated = result as Estimated
        assertEquals(GlyphMetricsCache.DIGIT_CELLS, estimated.metrics.widthCells, 1e-6f)
        assertTrue(estimated.estimated)
        assertTrue(estimated.metrics.estimated)
        assertTrue(estimated.reason.contains("数字"))
    }

    @Test
    fun `缺表拉丁字母按拉丁类目估宽`() {
        // 红点：拉丁字母被按标点 / 空格类目估宽，宽度 / 原因断言会红。
        val result = cache().measure(
            char = 'k', fontId = "SongTi", fontSizePx = 18f,
            halfWidth = true, vertical = false, widthTable = table(),
        )
        assertTrue(result is Estimated)
        val estimated = result as Estimated
        assertEquals(GlyphMetricsCache.LATIN_CELLS, estimated.metrics.widthCells, 1e-6f)
        assertTrue(estimated.reason.contains("拉丁"))
    }

    @Test
    fun `缺表标点按标点类目估宽`() {
        // 红点：句读标点被按字母类目估宽，宽度 / 原因断言会红。
        val result = cache().measure(
            char = ';', fontId = "SongTi", fontSizePx = 18f,
            halfWidth = true, vertical = false, widthTable = table(),
        )
        assertTrue(result is Estimated)
        val estimated = result as Estimated
        assertEquals(GlyphMetricsCache.PUNCT_CELLS, estimated.metrics.widthCells, 1e-6f)
        assertTrue(estimated.reason.contains("标点"))
    }

    @Test
    fun `缺表空格按空格类目估宽`() {
        // 红点：空白被按数字 / 字母类目估宽，宽度 / 原因断言会红。
        val result = cache().measure(
            char = ' ', fontId = "SongTi", fontSizePx = 18f,
            halfWidth = true, vertical = false, widthTable = table(),
        )
        assertTrue(result is Estimated)
        val estimated = result as Estimated
        assertEquals(GlyphMetricsCache.SPACE_CELLS, estimated.metrics.widthCells, 1e-6f)
        assertTrue(estimated.reason.contains("空格"))
    }

    @Test
    fun `竖排全角字主维度取字高`() {
        // 红点：竖排仍按横向宽度口径出值，或字高未记 1 格，高度 / 方向标记断言会红。
        val result = cache().measure(
            char = "文"[0], fontId = "SongTi", fontSizePx = 18f,
            halfWidth = false, vertical = true, widthTable = table(),
        )
        assertTrue(result is Measured)
        val metrics = (result as Measured).metrics
        assertTrue(metrics.vertical)
        assertEquals(GlyphMetricsCache.FULL_WIDTH_CELLS, metrics.heightCells, 1e-6f)
    }

    @Test
    fun `同键二次查询缓存命中并累计命中率`() {
        // 红点：二次查询未命中重算，或命中率未随命中累计，类型 / 命中率断言会红。
        val cache = cache()
        val first = cache.measure(
            char = 'a', fontId = "SongTi", fontSizePx = 18f,
            halfWidth = true, vertical = false, widthTable = table(),
        )
        assertTrue(first is Measured)
        assertEquals(0f, (first as Measured).hitRate, 1e-6f)

        val second = cache.measure(
            char = 'a', fontId = "SongTi", fontSizePx = 18f,
            halfWidth = true, vertical = false, widthTable = table(),
        )
        assertTrue(second is Measured)
        assertEquals(0.5f, (second as Measured).hitRate, 1e-6f)
    }

    @Test
    fun `超容量 LRU 淘汰后重算不报错`() {
        // 红点：淘汰时抛异常 / 返回数据不足，或被淘汰键重算后取不出值，状态 / 淘汰数 / 重算值断言会红。
        val cache = cache(capacity = 2)
        cache.measure('a', "SongTi", 18f, true, false, table())
        cache.measure('b', "SongTi", 18f, true, false, table())

        val third = cache.measure('c', "SongTi", 18f, true, false, table())
        assertTrue(third is Evicted)
        val evicted = third as Evicted
        assertEquals(1, evicted.evicted)
        assertTrue(evicted.reason.contains("LRU"))

        // 被淘汰的 a 重算时容量仍满，再次按 LRU 淘汰 b 后回填；状态为 Evicted，宽度仍取表值。
        val remeasure = cache.measure('a', "SongTi", 18f, true, false, table())
        assertTrue(remeasure is Evicted)
        assertEquals(1, (remeasure as Evicted).evicted)
        assertEquals(0.55f, remeasure.metrics.widthCells, 1e-6f)
    }

    @Test
    fun `登记测定值优先于类目估计`() {
        // 红点：登记值被缺表类目估宽覆盖，宽度断言会红。
        val cache = cache()
        val registered = cache.registerMeasured(
            char = 'q', fontId = "SongTi", fontSizePx = 18f,
            halfWidth = true, widthCells = 0.42f,
        )
        assertTrue(registered is Measured)

        val result = cache.measure(
            char = 'q', fontId = "SongTi", fontSizePx = 18f,
            halfWidth = true, vertical = false, widthTable = mapOf('z' to 0.3f),
        )
        assertTrue(result is Measured)
        assertEquals(0.42f, (result as Measured).metrics.widthCells, 1e-6f)
    }

    @Test
    fun `估计值携带估计标记与类目原因`() {
        // 红点：估宽结果未带估计标记，或原因未点出类目，标记 / 原因断言会红。
        val result = cache().measure(
            char = 'x', fontId = "SongTi", fontSizePx = 18f,
            halfWidth = true, vertical = false, widthTable = table(),
        )
        assertTrue(result is Estimated)
        val estimated = result as Estimated
        assertTrue(estimated.estimated)
        assertTrue(estimated.metrics.estimated)
        assertTrue(estimated.reason.isNotBlank())
        assertTrue(estimated.reason.contains("估宽"))
    }

    @Test
    fun `字号非正拒绝度量与登记`() {
        // 红点：0 / 负字号被按 0 宽或默认宽度静默兜底，类型 / 原因断言会红。
        val zero = cache().measure(
            char = 'a', fontId = "SongTi", fontSizePx = 0f,
            halfWidth = true, vertical = false, widthTable = table(),
        )
        assertTrue(zero is InsufficientData)
        assertTrue((zero as InsufficientData).reason.contains("字号"))

        val negative = cache().registerMeasured(
            char = 'a', fontId = "SongTi", fontSizePx = -1f,
            halfWidth = true, widthCells = 0.5f,
        )
        assertTrue(negative is InsufficientData)
        assertTrue((negative as InsufficientData).reason.contains("字号"))
    }

    @Test
    fun `字体标识空白拒绝`() {
        // 红点：空白字体标识被当成有效键入缓存，类型 / 原因断言会红。
        val blank = cache().measure(
            char = 'a', fontId = "   ", fontSizePx = 18f,
            halfWidth = true, vertical = false, widthTable = table(),
        )
        assertTrue(blank is InsufficientData)
        assertTrue((blank as InsufficientData).reason.contains("字体标识"))
    }

    @Test
    fun `宽度表为空拒绝度量`() {
        // 红点：空表被放行并按类目兜底出宽，类型 / 原因断言会红。
        val result = cache().measure(
            char = 'a', fontId = "SongTi", fontSizePx = 18f,
            halfWidth = true, vertical = false, widthTable = emptyMap(),
        )
        assertTrue(result is InsufficientData)
        assertTrue((result as InsufficientData).reason.contains("宽度表"))
    }

    @Test
    fun `同一字重复登记宽度冲突落数据不足`() {
        // 红点：冲突后登值静默覆盖旧值，或不报冲突，类型 / 原因断言会红。
        val cache = cache()
        val first = cache.registerMeasured(
            char = 'x', fontId = "SongTi", fontSizePx = 18f,
            halfWidth = true, widthCells = 0.5f,
        )
        assertTrue(first is Measured)

        val conflict = cache.registerMeasured(
            char = 'x', fontId = "SongTi", fontSizePx = 18f,
            halfWidth = true, widthCells = 0.3f,
        )
        assertTrue(conflict is InsufficientData)
        assertTrue((conflict as InsufficientData).reason.contains("冲突"))
    }

    @Test
    fun `同输入两次度量结果确定性一致`() {
        // 红点：同规格两次度量因内部次序 / 哈希漂移出不同值，度量相等断言会红。
        val table = table()
        val first = cache().measure('k', "SongTi", 18f, true, false, table)
        val second = cache().measure('k', "SongTi", 18f, true, false, table)
        assertTrue(first::class == second::class)
        assertEquals((first as Estimated).metrics, (second as Estimated).metrics)
    }

    @Test
    fun `缓存容量非正拒绝`() {
        // 红点：0 容量被当成合法缓存继续入条目，类型 / 原因断言会红。
        val broken = GlyphMetricsCache(capacity = 0)
        val result = broken.measure(
            char = 'a', fontId = "SongTi", fontSizePx = 18f,
            halfWidth = true, vertical = false, widthTable = table(),
        )
        assertTrue(result is InsufficientData)
        assertTrue((result as InsufficientData).reason.contains("容量"))
    }

    @Test
    fun `同宽重复登记幂等保留原测定值`() {
        // 红点：同宽二次登记被误判冲突，或覆盖出不等度量，类型 / 度量相等断言会红。
        val cache = cache()
        val first = cache.registerMeasured(
            char = 'y', fontId = "SongTi", fontSizePx = 18f,
            halfWidth = true, widthCells = 0.48f,
        )
        val second = cache.registerMeasured(
            char = 'y', fontId = "SongTi", fontSizePx = 18f,
            halfWidth = true, widthCells = 0.48f,
        )
        assertTrue(first is Measured)
        assertTrue(second is Measured)
        assertEquals((first as Measured).metrics, (second as Measured).metrics)
    }
}
