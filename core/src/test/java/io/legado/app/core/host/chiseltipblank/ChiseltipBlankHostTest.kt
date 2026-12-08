package io.legado.app.core.host.chiseltipblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 六种兜底包测试：六类异常各一、正常、优先级、归一、非 null、幂等、空态齐套。
 */
class ChiseltipBlankHostTest {

    private fun input(w: Double, h: Double, t: Double, d: Double) =
        ChiseltipBlankInput(w, h, t, d)

    @Test
    fun `合法输入归为正常态`() {
        val host = ChiseltipBlankHost()
        val fallback = host.resolve(input(24.0, 12.0, 4.0, 0.5))
        assertEquals(ChiseltipBlankKind.VALID, fallback.kind)
        assertTrue(host.state() is ChiseltipBlankState.Ready)
    }

    @Test
    fun `宽为零命中空砖面`() {
        val host = ChiseltipBlankHost()
        val fallback = host.resolve(input(0.0, 12.0, 4.0, 0.5))
        assertEquals(ChiseltipBlankKind.EMPTY_SURFACE, fallback.kind)
    }

    @Test
    fun `高为零命中空砖面`() {
        val host = ChiseltipBlankHost()
        val fallback = host.resolve(input(24.0, 0.0, 4.0, 0.5))
        assertEquals(ChiseltipBlankKind.EMPTY_SURFACE, fallback.kind)
    }

    @Test
    fun `坯厚为零命中零厚度`() {
        val host = ChiseltipBlankHost()
        val fallback = host.resolve(input(24.0, 12.0, 0.0, 0.5))
        assertEquals(ChiseltipBlankKind.ZERO_THICKNESS, fallback.kind)
    }

    @Test
    fun `负纹样密度命中负密度兜底`() {
        val host = ChiseltipBlankHost()
        val fallback = host.resolve(input(24.0, 12.0, 4.0, -0.2))
        assertEquals(ChiseltipBlankKind.NEGATIVE_DENSITY, fallback.kind)
    }

    @Test
    fun `全 NaN 命中非数值兜底`() {
        val host = ChiseltipBlankHost()
        val fallback = host.resolve(
            input(Double.NaN, Double.NaN, Double.NaN, Double.NaN)
        )
        assertEquals(ChiseltipBlankKind.ALL_NAN, fallback.kind)
    }

    @Test
    fun `宽超上限命中极巨`() {
        val host = ChiseltipBlankHost()
        val fallback = host.resolve(input(600.0, 12.0, 4.0, 0.5))
        assertEquals(ChiseltipBlankKind.OVERSIZE, fallback.kind)
    }

    @Test
    fun `厚超上限命中极巨`() {
        val host = ChiseltipBlankHost()
        val fallback = host.resolve(input(24.0, 12.0, 60.0, 0.5))
        assertEquals(ChiseltipBlankKind.OVERSIZE, fallback.kind)
    }

    @Test
    fun `宽低于下限命中极微`() {
        val host = ChiseltipBlankHost()
        val fallback = host.resolve(input(0.1, 12.0, 4.0, 0.5))
        assertEquals(ChiseltipBlankKind.UNDERSIZE, fallback.kind)
    }

    @Test
    fun `厚低于下限命中极微`() {
        val host = ChiseltipBlankHost()
        val fallback = host.resolve(input(24.0, 12.0, 0.1, 0.5))
        assertEquals(ChiseltipBlankKind.UNDERSIZE, fallback.kind)
    }

    @Test
    fun `兜底对象字段全部非空`() {
        val host = ChiseltipBlankHost()
        val fallback = host.resolve(input(0.0, 0.0, 0.0, -1.0))
        assertNotNull(fallback.normalized)
        assertNotNull(fallback.note)
        assertTrue(fallback.note.isNotBlank())
    }

    @Test
    fun `NaN 归一替换为安全下限`() {
        val host = ChiseltipBlankHost()
        val fallback = host.resolve(
            input(Double.NaN, Double.NaN, Double.NaN, Double.NaN)
        )
        assertEquals(BLANK_MIN_WIDTH_CM, fallback.normalized.widthCm, 1e-6)
        assertEquals(BLANK_MIN_HEIGHT_CM, fallback.normalized.heightCm, 1e-6)
        assertEquals(BLANK_MIN_THICKNESS_CM, fallback.normalized.thicknessCm, 1e-6)
        assertEquals(BLANK_MIN_DENSITY, fallback.normalized.density, 1e-6)
    }

    @Test
    fun `超上限归一压到边界值`() {
        val host = ChiseltipBlankHost()
        val fallback = host.resolve(input(600.0, 600.0, 60.0, 2.0))
        assertEquals(BLANK_MAX_WIDTH_CM, fallback.normalized.widthCm, 1e-6)
        assertEquals(BLANK_MAX_HEIGHT_CM, fallback.normalized.heightCm, 1e-6)
        assertEquals(BLANK_MAX_THICKNESS_CM, fallback.normalized.thicknessCm, 1e-6)
        assertEquals(BLANK_MAX_DENSITY, fallback.normalized.density, 1e-6)
    }

    @Test
    fun `负密度归一归零`() {
        val host = ChiseltipBlankHost()
        val fallback = host.resolve(input(24.0, 12.0, 4.0, -0.5))
        assertEquals(0.0, fallback.normalized.density, 1e-6)
    }

    @Test
    fun `空砖面保守 salvage 量为零`() {
        val host = ChiseltipBlankHost()
        val fallback = host.resolve(input(0.0, 12.0, 4.0, 0.5))
        assertEquals(0.0, fallback.salvageVolumeCm3, 1e-6)
    }

    @Test
    fun `同输入两次兜底类别一致 幂等`() {
        val host = ChiseltipBlankHost()
        val first = host.resolve(input(0.1, 12.0, 4.0, 0.5)).kind
        val second = host.resolve(input(0.1, 12.0, 4.0, 0.5)).kind
        assertEquals(first, second)
    }

    @Test
    fun `NaN 优先于空砖面判定`() {
        val host = ChiseltipBlankHost()
        val fallback = host.resolve(input(Double.NaN, 0.0, 4.0, 0.5))
        assertEquals(ChiseltipBlankKind.ALL_NAN, fallback.kind)
    }

    @Test
    fun `新建宿主未解析状态为空`() {
        val host = ChiseltipBlankHost()
        assertNull(host.state())
        assertEquals(0, host.resolveCallCount())
    }

    @Test
    fun `复位后清空结果与命中表`() {
        val host = ChiseltipBlankHost()
        host.resolve(input(0.0, 12.0, 4.0, 0.5))
        host.reset()
        assertNull(host.state())
        assertEquals(0, host.resolveCallCount())
        assertTrue(host.degradedHitMap().isEmpty())
    }

    @Test
    fun `audit lists violated and clamped fields`() {
        val host = ChiseltipBlankHost()
        val fallback = host.resolve(input(600.0, 12.0, 4.0, 0.5))
        assertEquals(listOf(BLANK_FIELD_WIDTH), fallback.audit.violatedFields)
        assertTrue(fallback.audit.clampedFields.contains(BLANK_FIELD_WIDTH))
    }

    @Test
    fun `stats tally degraded hit and current kind code`() {
        val host = ChiseltipBlankHost()
        host.resolve(input(0.0, 12.0, 4.0, 0.5))
        val stats = host.toStats()
        assertEquals(1, stats.resolveCalls)
        assertEquals(1, stats.degradedCount)
        assertEquals(ChiseltipBlankKind.EMPTY_SURFACE.code, stats.currentKindCode)
        assertTrue(stats.degradedHits.containsKey(ChiseltipBlankKind.EMPTY_SURFACE.label))
    }

    @Test
    fun `current kind and audit null before resolve`() {
        val host = ChiseltipBlankHost()
        assertNull(host.currentKind())
        assertNull(host.currentAudit())
        host.resolve(input(24.0, 12.0, 4.0, 0.5))
        assertNotNull(host.currentKind())
        assertNotNull(host.currentAudit())
    }

    @Test
    fun `valid salvage volume positive and note nonempty`() {
        val host = ChiseltipBlankHost()
        val fallback = host.resolve(input(24.0, 12.0, 4.0, 0.5))
        assertTrue(fallback.salvageVolumeCm3 > 0.0)
        assertTrue(fallback.note.isNotBlank())
    }
}
