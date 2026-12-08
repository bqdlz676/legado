package io.legado.app.core.host.nodejointblank

import io.legado.app.core.host.nodejointblank.BlankField
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

// 六种兜底测试：空竹段/零壁厚/负节长/全 NaN/极巨/极微各返回确定对象，
// 覆盖回落值、有限性、夹取标记、幂等与空态不抛异常。

class BlankHostTest {

    private val host = BlankHost()

    @Test
    fun `空竹段零总长回落到长度下限`() {
        val result = host.resolve(BlankKind.EMPTY_SEGMENT, 30.0, 3.0, 0.0)
        assertEquals(BlankCode.OK_FALLBACK, result.code)
        assertEquals(BlankBound.LEN_MIN, result.safe.safeLength, 1e-9)
    }

    @Test
    fun `空竹段 NaN 总长同样回落下限`() {
        val result = host.resolve(BlankKind.EMPTY_SEGMENT, 30.0, 3.0, Double.NaN)
        assertEquals(BlankBound.LEN_MIN, result.safe.safeLength, 1e-9)
    }

    @Test
    fun `零壁厚回落到壁厚下限不留零`() {
        val result = host.resolve(BlankKind.ZERO_WALL, 30.0, 0.0, 300.0)
        assertEquals(BlankBound.WALL_MIN, result.safe.safeWall, 1e-9)
        assertTrue(result.safe.safeWall > 0.0)
    }

    @Test
    fun `零壁厚缺值同样回落下限`() {
        val result = host.resolve(BlankKind.ZERO_WALL, 30.0, Double.NaN, 300.0)
        assertEquals(BlankBound.WALL_MIN, result.safe.safeWall, 1e-9)
    }

    @Test
    fun `负节长提到下限不取绝对值`() {
        val result = host.resolve(BlankKind.NEGATIVE_LENGTH, 30.0, 3.0, -50.0)
        assertEquals(BlankBound.LEN_MIN, result.safe.safeLength, 1e-9)
        assertTrue(result.safe.safeLength > 0.0)
    }

    @Test
    fun `参数全 NaN 回落整套默认值`() {
        val result = host.resolve(
            BlankKind.ALL_NAN,
            Double.NaN,
            Double.NaN,
            Double.NaN
        )
        assertEquals(BlankStats.DEFAULT_DIA, result.safe.safeDiameter, 1e-9)
        assertEquals(BlankStats.DEFAULT_WALL, result.safe.safeWall, 1e-9)
        assertEquals(BlankStats.DEFAULT_LEN, result.safe.safeLength, 1e-9)
        assertTrue(result.safe.clamped)
    }

    @Test
    fun `极巨直径截到直径上限`() {
        val result = host.resolve(BlankKind.HUGE, 900.0, 3.0, 300.0)
        assertEquals(BlankBound.DIA_MAX, result.safe.safeDiameter, 1e-9)
    }

    @Test
    fun `极巨总长截到长度上限`() {
        val result = host.resolve(BlankKind.HUGE, 30.0, 3.0, 9000.0)
        assertEquals(BlankBound.LEN_MAX, result.safe.safeLength, 1e-9)
    }

    @Test
    fun `极微直径提到直径下限`() {
        val result = host.resolve(BlankKind.TINY, 2.0, 3.0, 300.0)
        assertEquals(BlankBound.DIA_MIN, result.safe.safeDiameter, 1e-9)
    }

    @Test
    fun `极微壁厚提到壁厚下限`() {
        val result = host.resolve(BlankKind.TINY, 30.0, 0.1, 300.0)
        assertEquals(BlankBound.WALL_MIN, result.safe.safeWall, 1e-9)
    }

    @Test
    fun `任一兜底结果安全对象非空且字段有限`() {
        val kinds = BlankKind.values()
        for (kind in kinds) {
            val result = host.resolve(kind, Double.NaN, Double.NaN, Double.NaN)
            assertNotNull(result.safe)
            assertTrue(result.safe.safeDiameter.isFinite())
            assertTrue(result.safe.safeWall.isFinite())
            assertTrue(result.safe.safeLength.isFinite())
        }
    }

    @Test
    fun `兜底结果均带回落说明`() {
        val result = host.resolve(BlankKind.HUGE, 900.0, 3.0, 300.0)
        assertTrue(result.safe.note.isNotBlank())
    }

    @Test
    fun `同一入参重复解析结果一致幂等`() {
        val first = host.resolve(BlankKind.TINY, 2.0, 0.1, 5.0)
        val second = host.resolve(BlankKind.TINY, 2.0, 0.1, 5.0)
        assertEquals(first.safe.safeDiameter, second.safe.safeDiameter, 1e-12)
        assertEquals(first.safe.safeWall, second.safe.safeWall, 1e-12)
        assertEquals(first.safe.safeLength, second.safe.safeLength, 1e-12)
    }

    @Test
    fun `空竹段可用直径仍被正常夹取`() {
        val result = host.resolve(BlankKind.EMPTY_SEGMENT, 900.0, 3.0, Double.NaN)
        assertEquals(BlankBound.DIA_MAX, result.safe.safeDiameter, 1e-9)
    }

    @Test
    fun `极巨壁厚截到壁厚上限`() {
        val result = host.resolve(BlankKind.HUGE, 30.0, 300.0, 300.0)
        assertEquals(BlankBound.WALL_MAX, result.safe.safeWall, 1e-9)
    }

    @Test
    fun `修正发生时夹取标记为真`() {
        val result = host.resolve(BlankKind.TINY, 2.0, 0.1, 5.0)
        assertTrue(result.safe.clamped)
    }

    @Test
    fun `batch summary counts fallback and per field fixes`() {
        val results = listOf(
            host.resolve(BlankKind.HUGE, 900.0, 3.0, 300.0),
            host.resolve(BlankKind.EMPTY_SEGMENT, 30.0, 3.0, 0.0)
        )
        val summary = host.summarize(results)
        assertEquals(2, summary.total)
        assertEquals(2, summary.fallbackCount)
        assertEquals(1, summary.diameterFixes)
        assertEquals(0, summary.wallFixes)
        assertEquals(1, summary.lengthFixes)
    }

    @Test
    fun `empty batch summary all zero`() {
        val summary = host.summarize(emptyList())
        assertEquals(0, summary.total)
        assertEquals(0, summary.fallbackCount)
        assertEquals(0, summary.diameterFixes)
    }

    @Test
    fun `kind count labels and margin to bound`() {
        assertEquals(6, host.kindLabels().size)
        assertEquals(20.0, BlankStats.marginToBound(30.0, BlankField.DIAMETER), 1e-9)
        assertEquals(400.0, BlankStats.marginToBound(900.0, BlankField.DIAMETER), 1e-9)
    }

    @Test
    fun `resolve all preserves order and length`() {
        val inputs = listOf(
            BlankInput(BlankKind.HUGE, 900.0, 3.0, 300.0),
            BlankInput(BlankKind.TINY, 2.0, 0.1, 5.0)
        )
        assertEquals(2, host.resolveAll(inputs).size)
        assertEquals(BlankField.DIAMETER.label, host.clampedFieldNames(host.resolve(BlankKind.HUGE, 900.0, 3.0, 300.0)).first())
    }
}
