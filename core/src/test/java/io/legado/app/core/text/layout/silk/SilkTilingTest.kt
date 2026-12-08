package io.legado.app.core.text.layout.silk

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 绢帛平铺内核单测：坐标回绕、负坐标兜底、样本合法性、相位偏移、铺砖取整加一、
 * 无缝校验、判缝差值与位置、强度与坐标钳制、统计对账。纯 JVM 夹具，不读资产、不联网、不依赖既有包。
 */
class SilkTilingTest {

    /** 打包 0xAARRGGBB；测试夹具自给位运算，不引兄弟包颜色工具。 */
    private fun argb(a: Int, r: Int, g: Int, b: Int): Int =
        (a shl 24) or (r shl 16) or (g shl 8) or b

    /** 4×4 索引纹理：格内填自身序号灰度，便于回绕比对同一格。 */
    private fun indexedPattern(): TilePattern {
        val samples = IntArray(16) { i -> argb(255, i, i, i) }
        return TilePattern(4, samples)
    }

    /** 4×4 纯色无缝纹理：四边首尾同色，两个方向都无接缝。 */
    private fun solidPattern(color: Int): TilePattern {
        return TilePattern(4, IntArray(16) { color })
    }

    /** ① sampleAt 回绕正确：跨边长的坐标折回同相位格。 */
    @Test
    fun `sampleAt wraps around the tile edge`() {
        val tile = indexedPattern()
        assertEquals(tile.sampleAt(0, 0), tile.sampleAt(4, 0))
        assertEquals(tile.sampleAt(1, 1), tile.sampleAt(5, 1))
        assertEquals(tile.sampleAt(3, 3), tile.sampleAt(7, 3))
    }

    /** ② 负坐标取模不为负：折回 [0, size)，且与正坐标同格。 */
    @Test
    fun `negative coordinates wrap without going negative`() {
        val tile = indexedPattern()
        assertEquals(tile.sampleAt(3, 2), tile.sampleAt(-1, 2))
        assertEquals(tile.sampleAt(0, 0), tile.sampleAt(-4, -4))
        assertEquals(tile.sampleAt(3, 2), tile.sampleAt(-1, 2))
        val phase = TileMap.phaseFor(-1, -1, 3, 2, 4)
        assertTrue(phase.first >= 0 && phase.second >= 0)
    }

    /** ③ sizePx ≤ 0 判 invalid：边长为零或负都不可用。 */
    @Test
    fun `non positive size is invalid`() {
        assertTrue(TilePattern(0, IntArray(0)).invalid)
        assertTrue(TilePattern(-2, IntArray(4)).invalid)
    }

    /** ④ 样本长度不匹配判 invalid：条数多于或少于 sizePx² 都不可用。 */
    @Test
    fun `sample length mismatch is invalid`() {
        assertTrue(TilePattern(4, IntArray(15)).invalid)
        assertTrue(TilePattern(4, IntArray(17)).invalid)
        assertFalse(TilePattern(4, IntArray(16)).invalid)
    }

    /** ⑤ phaseFor 与 origin 偏移一致：减原点后回绕，平移原点相位随之平移。 */
    @Test
    fun `phaseFor follows the origin offset`() {
        val phase = TileMap.phaseFor(3, 2, 3, 2, 4)
        assertEquals(0, phase.first)
        assertEquals(0, phase.second)

        val shifted = TileMap.phaseFor(4, 3, 3, 2, 4)
        assertEquals(1, shifted.first)
        assertEquals(1, shifted.second)

        val wrapped = TileMap.phaseFor(-1, -1, 3, 2, 4)
        assertEquals(0, wrapped.first)
        assertEquals(1, wrapped.second)
    }

    /** ⑥ repeatCount 向上取整并 +1：非整除进一，整除也多铺一块兜边缘缝。 */
    @Test
    fun `repeatCount rounds up and adds one seam margin`() {
        val uneven = TileMap.repeatCount(10, 9, 4)
        assertEquals(4, uneven.first)
        assertEquals(4, uneven.second)

        val exact = TileMap.repeatCount(8, 8, 4)
        assertEquals(3, exact.first)
        assertEquals(3, exact.second)
    }

    /** ⑦ 无缝纹理判无 seam：纯色四边首尾相等，两方向差值为零。 */
    @Test
    fun `seamless pattern reports no seam`() {
        val tile = solidPattern(argb(255, 200, 190, 170))
        val side = SeamCheck.check(tile, SeamAxis.LEFT_RIGHT)
        val top = SeamCheck.check(tile, SeamAxis.TOP_BOTTOM)
        assertFalse(side.seam)
        assertFalse(top.seam)
        assertEquals(0, side.maxDelta)
        assertEquals(0, top.maxDelta)
    }

    /** ⑧ 首尾列不等判 seam 并给最大差：错行定位到具体行，差值按通道和计。 */
    @Test
    fun `mismatched edge reports seam with max delta and index`() {
        val base = argb(255, 200, 190, 170)
        val samples = IntArray(16) { base }
        samples[1 * 4 + 3] = argb(255, 200, 160, 170)
        val tile = TilePattern(4, samples)

        val result = SeamCheck.check(tile, SeamAxis.LEFT_RIGHT)
        assertTrue(result.seam)
        assertEquals(30, result.maxDelta)
        assertEquals(1, result.seamIndex)

        // 容差注入：差值落在容差内不判缝，超出才判。
        assertFalse(SeamCheck.check(tile, SeamAxis.LEFT_RIGHT, tolerance = 30).seam)
        assertTrue(SeamCheck.check(tile, SeamAxis.LEFT_RIGHT, tolerance = 29).seam)
    }

    /** ⑨ strength 越界钳制标 clamped：≤0 与 >1 都收进边界并标注。 */
    @Test
    fun `out of range strength is clamped and marked`() {
        val base = argb(255, 200, 190, 170)
        val glow = argb(255, 230, 200, 140)
        assertTrue(WarmGlow.shade(0.5, 0.5, base, glow, 0.0).clamped)
        assertTrue(WarmGlow.shade(0.5, 0.5, base, glow, 1.5).clamped)
        assertFalse(WarmGlow.shade(0.5, 0.5, base, glow, 0.5).clamped)
    }

    /** ⑩ nx/ny 越界钳制标 clamped：坐标收进 0..1 并标注，界内不标。 */
    @Test
    fun `out of range coordinates are clamped and marked`() {
        val base = argb(255, 200, 190, 170)
        val glow = argb(255, 230, 200, 140)
        assertTrue(WarmGlow.shade(1.2, -0.3, base, glow, 0.5).clamped)
        assertTrue(WarmGlow.shade(-0.1, 1.8, base, glow, 0.5).clamped)
        assertFalse(WarmGlow.shade(0.0, 1.0, base, glow, 0.5).clamped)
    }

    /** ⑪ 统计与输入一致：行列、三类次数、最大接缝差、平均色差逐项对账。 */
    @Test
    fun `stats match the recorded inputs`() {
        val stats = SilkStats()
        val base = argb(255, 200, 190, 170)
        val glow = argb(255, 230, 200, 140)

        stats.recordLayout(4, 5)
        stats.recordPattern(TilePattern(4, IntArray(15)))
        stats.recordPattern(solidPattern(base))

        val seamTile = TilePattern(4, IntArray(16) { base })
        seamTile.samples[1 * 4 + 3] = argb(255, 200, 160, 170)
        val seam = SeamCheck.check(seamTile, SeamAxis.LEFT_RIGHT)
        stats.recordSeam(seam)
        stats.recordSeam(SeamCheck.check(solidPattern(base), SeamAxis.LEFT_RIGHT))

        stats.recordGlow(WarmGlow.shade(1.2, 0.5, base, glow, 0.5))
        stats.recordGlow(WarmGlow.shade(0.5, 0.5, base, glow, 0.5))

        val snap = stats.snapshot()
        assertEquals(4, snap.tileCols)
        assertEquals(5, snap.tileRows)
        assertEquals(1, snap.invalidCount)
        assertEquals(1, snap.seamCount)
        assertEquals(1, snap.clampedCount)
        assertEquals(30, snap.maxSeamDelta)
        val avgColorDelta = assertNotNull(snap.avgColorDelta)
        assertEquals(15.0, avgColorDelta, 1e-9)
    }

    /** 补充 空统计全零：无记录时次数归零、最大差为零、平均色差为空。 */
    @Test
    fun `empty stats are all zero with no average`() {
        val snap = SilkStats.Empty
        assertEquals(0, snap.tileCols)
        assertEquals(0, snap.tileRows)
        assertEquals(0, snap.invalidCount)
        assertEquals(0, snap.seamCount)
        assertEquals(0, snap.clampedCount)
        assertEquals(0, snap.maxSeamDelta)
        assertNull(snap.avgColorDelta)
    }

    /** 补充 双线性端点：(0,0) 取底色，(1,1) 取暖金，强度内单调过渡。 */
    @Test
    fun `bilinear endpoints resolve to base and glow`() {
        val base = argb(255, 200, 190, 170)
        val glow = argb(255, 230, 200, 140)
        assertEquals(base, WarmGlow.shade(0.0, 0.0, base, glow, 1.0).argb)
        assertEquals(glow, WarmGlow.shade(1.0, 1.0, base, glow, 1.0).argb)
        val mid = WarmGlow.shade(0.5, 0.5, base, glow, 1.0)
        assertTrue(mid.argb != base && mid.argb != glow)
    }

    /** 补充 invalid 样本取样回落安全值：不抛除零或越界。 */
    @Test
    fun `invalid pattern samples fall back safely`() {
        val bad = TilePattern(0, IntArray(0))
        assertEquals(0, bad.sampleAt(1, 1))
        val result = SeamCheck.check(bad, SeamAxis.LEFT_RIGHT)
        assertFalse(result.seam)
        assertEquals(-1, result.seamIndex)
    }
}
