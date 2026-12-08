package io.legado.app.core.text.layout.terrain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

/**
 * 地形隆起：高程场采样 / 法线差分 / 明暗 / 坡度分档 / 统计 圈单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单①–⑪：越界回绕、长度不匹配判 invalid、缺失回落 0 标 missing、
 * 中心差分法线方向正确且归一、cellPx ≤0 钳制标 clamped、邻域全缺失返垂直向上标 missing、
 * 亮度随光源仰角变化、ambient 越界钳制标 clamped、亮度不低于下限、
 * 阈值不合升序判 invalid 回落默认、统计与输入一致。
 * 夹具 3×3 场按行优先 [0,1,2 / 3,4,5 / 6,7,8]，cellPx=1；几何单位与生产件同系。
 */
class TerrainKernelTest {

    private fun field3x3(): HeightField =
        HeightField(cols = 3, rows = 3, cellPx = 1, heights = intArrayOf(0, 1, 2, 3, 4, 5, 6, 7, 8))

    /** ① 越界行列周期回绕：左越界接右缘、右越界接左缘、上越界接下缘。 */
    @Test
    fun `越界行列周期回绕接边`() {
        val field = field3x3()

        assertEquals(2, field.heightAt(-1, 0).height)
        assertEquals(0, field.heightAt(3, 0).height)
        assertEquals(6, field.heightAt(0, -1).height)
        assertEquals(0, field.heightAt(0, 3).height)
    }

    /** ② 长度与网格不匹配判 invalid；尺寸非正判 invalid；合法场不标 invalid。 */
    @Test
    fun `长度不匹配判 invalid`() {
        val short = HeightField(cols = 3, rows = 3, cellPx = 1, heights = IntArray(8) { it })
        assertTrue(short.invalid)

        val zeroCols = HeightField(cols = 0, rows = 3, cellPx = 1, heights = IntArray(0))
        assertTrue(zeroCols.invalid)

        assertFalse(field3x3().invalid)
    }

    /** ③ 缺失格点回落 0 并标 missing；普通格点高程原样返回、不标 missing。 */
    @Test
    fun `缺失值回落零并标 missing`() {
        val field = HeightField(
            cols = 2,
            rows = 2,
            cellPx = 1,
            heights = intArrayOf(HeightField.MISSING, 1, 2, 3),
        )

        val missing = field.heightAt(0, 0)
        assertEquals(0, missing.height)
        assertTrue(missing.missing)

        val normal = field.heightAt(1, 0)
        assertEquals(1, normal.height)
        assertFalse(normal.missing)
    }

    /** ④ 中心差分法线：沿列抬升的坡，法线向 −x 倾、z 向上，且为单位向量。 */
    @Test
    fun `中心差分法线方向正确且归一`() {
        // 每列等高、高程随列 +10：row0 [0,10,20]，row1 同，row2 同。
        val field = HeightField(
            cols = 3,
            rows = 3,
            cellPx = 1,
            heights = intArrayOf(0, 10, 20, 0, 10, 20, 0, 10, 20),
        )

        val n = Normal.normalAt(field, c = 1, r = 1, rawCellPx = 1)

        assertTrue(n.nx < 0.0)
        assertEquals(0.0, n.ny, 1e-9)
        assertTrue(n.nz > 0.0)
        val len = sqrt(n.nx * n.nx + n.ny * n.ny + n.nz * n.nz)
        assertEquals(1.0, len, 1e-9)
        assertFalse(n.missing)
        assertFalse(n.clamped)
    }

    /** ⑤ cellPx ≤0 钳到 1 并标 clamped；正 cellPx 不标 clamped。 */
    @Test
    fun `cellPx 非正钳制并标 clamped`() {
        val zero = Normal.normalAt(field3x3(), 1, 1, rawCellPx = 0)
        assertTrue(zero.clamped)

        val negative = Normal.normalAt(field3x3(), 1, 1, rawCellPx = -5)
        assertTrue(negative.clamped)

        val positive = Normal.normalAt(field3x3(), 1, 1, rawCellPx = 2)
        assertFalse(positive.clamped)
    }

    /** ⑥ 邻域全缺失返垂直向上 (0,0,1) 并标 missing。 */
    @Test
    fun `邻域全缺失返垂直向上标 missing`() {
        val field = HeightField(
            cols = 3,
            rows = 3,
            cellPx = 1,
            heights = IntArray(9) { HeightField.MISSING },
        )

        val n = Normal.normalAt(field, 1, 1, rawCellPx = 1)

        assertTrue(n.missing)
        assertEquals(0.0, n.nx, 1e-9)
        assertEquals(0.0, n.ny, 1e-9)
        assertEquals(1.0, n.nz, 1e-9)
    }

    /** ⑦ 平坦面亮度随光源仰角升高而增大：正上直射亮、贴地平照暗。 */
    @Test
    fun `亮度随光源仰角变化`() {
        val flat = NormalResult(0.0, 0.0, 1.0, missing = false, clamped = false)

        val overhead = Relief.shade(flat, lightAzimuthDeg = 0.0, lightElevationDeg = 90.0, ambient = 0.2)
        val horizon = Relief.shade(flat, lightAzimuthDeg = 0.0, lightElevationDeg = 0.0, ambient = 0.2)

        assertTrue(overhead.brightness > horizon.brightness)
        assertEquals(1.0, overhead.brightness, 1e-9)
        assertEquals(0.2, horizon.brightness, 1e-9)
    }

    /** ⑧ ambient 越出 [0,1] 钳制并标 clamped；区间内不标。 */
    @Test
    fun `ambient 越界钳制并标 clamped`() {
        val flat = NormalResult(0.0, 0.0, 1.0, missing = false, clamped = false)

        val high = Relief.shade(flat, 0.0, 90.0, ambient = 1.5)
        assertTrue(high.clamped)
        assertTrue(high.brightness in 0.0..1.0)

        val low = Relief.shade(flat, 0.0, 0.0, ambient = -0.3)
        assertTrue(low.clamped)
        assertTrue(low.brightness in 0.0..1.0)

        val inside = Relief.shade(flat, 0.0, 90.0, ambient = 0.4)
        assertFalse(inside.clamped)
    }

    /** ⑨ 背光面漫反射为 0，亮度仍压在可注入下限之上，不沉成黑块。 */
    @Test
    fun `亮度不低于下限`() {
        val back = NormalResult(0.0, 0.0, -1.0, missing = false, clamped = false)

        val shade = Relief.shade(back, 0.0, 90.0, ambient = 0.0, minBrightness = 0.15)

        assertTrue(shade.brightness >= 0.15 - 1e-9)
        assertEquals(0.15, shade.brightness, 1e-9)
    }

    /** ⑩ 阈值不合升序判 invalid，分档回落默认阈值；结果档位与默认分档一致。 */
    @Test
    fun `阈值逆序判 invalid 回落默认`() {
        val bad = SlopeClassifier(thresholds = doubleArrayOf(30.0, 10.0, 45.0))
        assertTrue(bad.invalid)

        val result = bad.band(slopeDeg = 20.0)
        assertTrue(result.invalid)

        val fallback = SlopeClassifier().band(slopeDeg = 20.0)
        assertEquals(fallback.band, result.band)
        assertEquals(SlopeBand.HILL, result.band)
    }

    /** ⑪ 统计快照与输入逐项对账：格点 / 三类次数 / 高低程 / 各档格数 / 平均亮度。 */
    @Test
    fun `统计快照与输入一致`() {
        val stats = TerrainStats()

        stats.recordField(HeightField(2, 2, 1, intArrayOf(10, 20, 30, 40)))
        stats.recordNormal(NormalResult(0.0, 0.0, 1.0, missing = false, clamped = false))
        stats.recordNormal(NormalResult(0.0, 0.0, 1.0, missing = true, clamped = false))

        val flat = NormalResult(0.0, 0.0, 1.0, missing = false, clamped = false)
        stats.recordShade(Relief.shade(flat, 0.0, 90.0, ambient = 0.0))
        stats.recordShade(Relief.shade(flat, 0.0, 90.0, ambient = 1.5))

        val classifier = SlopeClassifier()
        stats.recordBand(classifier.band(10.0))
        stats.recordBand(classifier.band(80.0))

        val snap = stats.snapshot()
        assertEquals(4, snap.gridPoints)
        assertEquals(0, snap.invalidCount)
        assertEquals(1, snap.missingCount)
        assertEquals(2, snap.clampedCount)
        assertEquals(40, snap.maxHeight)
        assertEquals(10, snap.minHeight)
        assertEquals(1, snap.bandCounts[SlopeBand.PLAIN])
        assertEquals(0, snap.bandCounts[SlopeBand.HILL])
        assertEquals(0, snap.bandCounts[SlopeBand.MOUNTAIN])
        assertEquals(1, snap.bandCounts[SlopeBand.SNOW])
        val avgBrightness = assertNotNull(snap.avgBrightness)
        assertEquals(1.0, avgBrightness, 1e-9)
    }
}
