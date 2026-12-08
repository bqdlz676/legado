package io.legado.app.core.text.layout.waterprint

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 暗纹平铺内核单测：纹样裁决、整页覆盖、容量截断、跨页相位、正文避让、深浅定调、
 * 统计对账。纯 JVM 夹具，不读资产、不联网、不依赖既有包。
 *
 * 覆盖派单①–⑪：宽高非法回落、间距过密钳制、alpha 越界钳制、角度归一、整页铺满无空带、
 * 页面尺寸非法返空、超上限截断、相位连续与负页序钳 0、避让压制 / 泄漏 / 全盖、
 * 深色纸反色不反 alpha 与零透明度、统计与输入一致。
 * 夹具页面宽 360、高 600；几何单位与生产件同系。
 */
class WaterprintKernelTest {

    private fun normalTile(alpha: Float = 0.3f): Tile =
        Tile.of(widthPx = 64f, heightPx = 64f, angleDeg = 0f, spacingPx = 16f, alpha = alpha)

    /** ① 宽高 ≤0 判 invalid 回落默认尺寸。 */
    @Test
    fun `tile with non positive size is invalid and falls back to defaults`() {
        val badWidth = Tile.of(-1f, 64f, 0f, 16f, 0.3f)
        assertTrue(badWidth.invalid)
        assertEquals(Tile.DEFAULT_WIDTH, badWidth.widthPx, 0.001f)
        assertEquals(64f, badWidth.heightPx, 0.001f)

        val badHeight = Tile.of(64f, 0f, 0f, 16f, 0.3f)
        assertTrue(badHeight.invalid)
        assertEquals(64f, badHeight.widthPx, 0.001f)
        assertEquals(Tile.DEFAULT_HEIGHT, badHeight.heightPx, 0.001f)

        val good = normalTile()
        assertFalse(good.invalid)
    }

    /** ② 间距过小钳到最小间距并标 tooDense。 */
    @Test
    fun `spacing below minimum is clamped and marked too dense`() {
        val minSpacing = 8f
        val dense = Tile.of(64f, 64f, 0f, 2f, 0.3f, minSpacingPx = minSpacing)
        assertTrue(dense.tooDense)
        assertEquals(minSpacing, dense.spacingPx, 0.001f)

        val loose = Tile.of(64f, 64f, 0f, 20f, 0.3f, minSpacingPx = minSpacing)
        assertFalse(loose.tooDense)
        assertEquals(20f, loose.spacingPx, 0.001f)
    }

    /** ③ alpha 越 [0,1] 钳制并标 clamped。 */
    @Test
    fun `alpha out of range is clamped`() {
        val high = Tile.of(64f, 64f, 0f, 16f, 1.4f)
        assertTrue(high.alphaClamped)
        assertTrue(high.clamped)
        assertEquals(1f, high.alpha, 0.001f)

        val low = Tile.of(64f, 64f, 0f, 16f, -0.2f)
        assertTrue(low.alphaClamped)
        assertEquals(0f, low.alpha, 0.001f)

        val inRange = normalTile()
        assertFalse(inRange.alphaClamped)
    }

    /** ④ 角度归一化到 (−90, 90]。 */
    @Test
    fun `angle is normalized into minus ninety to ninety`() {
        val cases = listOf(135f, 200f, -90f, 90f, 180f, -135f, 0f)
        for (raw in cases) {
            val tile = Tile.of(64f, 64f, raw, 16f, 0.3f)
            assertTrue(tile.angleDeg > -90f)
            assertTrue(tile.angleDeg <= 90f)
        }
        assertEquals(-45f, Tile.of(64f, 64f, 135f, 16f, 0.3f).angleDeg, 0.001f)
        assertEquals(20f, Tile.of(64f, 64f, 200f, 16f, 0.3f).angleDeg, 0.001f)
        assertEquals(90f, Tile.of(64f, 64f, -90f, 16f, 0.3f).angleDeg, 0.001f)
        assertEquals(0f, Tile.of(64f, 64f, 180f, 16f, 0.3f).angleDeg, 0.001f)
    }

    /** ⑤ 铺满整页且页边无空带：首格贴原点，末格边沿越过页面边。 */
    @Test
    fun `tiling covers whole page without edge blank band`() {
        val grid = Tiling.tiles(normalTile(), 360f, 600f)
        assertFalse(grid.invalid)
        assertTrue(grid.origins.isNotEmpty())

        assertEquals(0f, grid.origins.minOf { it.x }, 0.001f)
        assertEquals(0f, grid.origins.minOf { it.y }, 0.001f)

        val tile = normalTile()
        val maxRight = grid.origins.maxOf { it.x + tile.widthPx }
        val maxBottom = grid.origins.maxOf { it.y + tile.heightPx }
        assertTrue(maxRight >= 360f)
        assertTrue(maxBottom >= 600f)

        for (origin in grid.origins) {
            assertTrue(origin.x >= 0f && origin.x < 360f)
            assertTrue(origin.y >= 0f && origin.y < 600f)
        }
    }

    /** ⑥ 页宽高 ≤0 返空列表并标 invalid，带原因。 */
    @Test
    fun `non positive page size returns empty grid marked invalid`() {
        val zeroWidth = Tiling.tiles(normalTile(), 0f, 600f)
        assertTrue(zeroWidth.invalid)
        assertEquals("page-size", zeroWidth.invalidReason)
        assertTrue(zeroWidth.origins.isEmpty())
        assertEquals(0, zeroWidth.totalSlots)

        val negativeHeight = Tiling.tiles(normalTile(), 360f, -12f)
        assertTrue(negativeHeight.invalid)
        assertTrue(negativeHeight.origins.isEmpty())
    }

    /** ⑦ 格数超上限截断并标 overCap。 */
    @Test
    fun `slot count above cap is truncated and marked over cap`() {
        val tiny = Tile.of(8f, 8f, 0f, 1f, 0.3f, minSpacingPx = 1f)
        val grid = Tiling.tiles(tiny, 360f, 600f, cap = 50)
        assertTrue(grid.overCap)
        assertEquals(50, grid.origins.size)
        assertTrue(grid.totalSlots > 50)
    }

    /** ⑧ 跨页相位连续；负 pageIndex 钳 0；非整数宽高取整标 rounded。 */
    @Test
    fun `seam phase stays continuous and negative index clamps to zero`() {
        val fractional = Tile.of(64.4f, 64.4f, 0f, 16f, 0.3f)
        val phaseNegative = Seamless.seamPhase(fractional, -3)
        assertTrue(phaseNegative.clamped)
        assertTrue(phaseNegative.rounded)
        val phaseZero = Seamless.seamPhase(fractional, 0)
        assertEquals(phaseZero.phaseX, phaseNegative.phaseX, 0.001f)
        assertEquals(phaseZero.phaseY, phaseNegative.phaseY, 0.001f)

        val phaseOne = Seamless.seamPhase(fractional, 1)
        val phaseTwo = Seamless.seamPhase(fractional, 2)
        // 相邻页相位差为整数步长的整数倍，接缝不出现半格错位。
        assertEquals(0f, phaseOne.phaseX % phaseOne.pitchXRounded, 0.001f)
        assertEquals(0f, phaseTwo.phaseY % phaseTwo.pitchYRounded, 0.001f)
        assertEquals(phaseOne.phaseX, phaseTwo.phaseX, 0.001f)

        val integer = normalTile()
        val phaseInt = Seamless.seamPhase(integer, 4)
        assertFalse(phaseInt.rounded)
        assertFalse(phaseInt.clamped)
    }

    /** ⑨ 正文内压到下限以下；压不住标 leaked；全盖标 hidden；空矩形标 noText。 */
    @Test
    fun `guard suppresses inside slots, flags leak and hidden`() {
        val tile = normalTile(alpha = 0.3f)
        val origins = listOf(
            TileOrigin(0f, 0f),
            TileOrigin(80f, 0f),
            TileOrigin(200f, 0f),
        )
        val rects = listOf(
            TextRect(0f, 0f, 64f, 64f),
            TextRect(80f, 0f, 20f, 64f),
        )

        val result = Guard.guard(tile, origins, rects, floorAlpha = 0.06f)
        assertFalse(result.noText)
        assertEquals(1, result.hiddenCount)
        assertEquals(1, result.suppressedCount)
        assertEquals(0, result.leakedCount)

        val hiddenSlot = result.slots[0]
        assertTrue(hiddenSlot.hidden)
        assertEquals(0f, hiddenSlot.alpha, 0.001f)

        val suppressedSlot = result.slots[1]
        assertTrue(suppressedSlot.suppressed)
        assertFalse(suppressedSlot.hidden)
        assertTrue(suppressedSlot.alpha <= 0.06f)

        val outsideSlot = result.slots[2]
        assertFalse(outsideSlot.suppressed)
        assertEquals(0.3f, outsideSlot.alpha, 0.001f)

        // 请求下限越界被回抬：压制未达原请求，命中格记 leaked。
        val leaky = Guard.guard(tile, origins, rects, floorAlpha = 1.5f)
        assertEquals(1, leaky.leakedCount)
        assertTrue(leaky.slots[1].leaked)

        // 正文矩形为空：原样返回并标 noText。
        val noText = Guard.guard(tile, origins, emptyList(), floorAlpha = 0.06f)
        assertTrue(noText.noText)
        assertEquals(0, noText.suppressedCount)
        assertEquals(0.3f, noText.slots[0].alpha, 0.001f)
    }

    /** ⑩ 深色纸反色不反 alpha；alpha 为 0 标 invisible。 */
    @Test
    fun `ink flips tone but not alpha and marks invisible at zero`() {
        val lightPaper = Ink.ink(normalTile(alpha = 0.3f), darkPaper = false)
        assertEquals(InkTone.DARK_ON_LIGHT, lightPaper.tone)
        assertFalse(lightPaper.invisible)
        assertEquals(0.3f, lightPaper.tile.alpha, 0.001f)

        val darkPaper = Ink.ink(normalTile(alpha = 0.3f), darkPaper = true)
        assertEquals(InkTone.LIGHT_ON_DARK, darkPaper.tone)
        assertFalse(darkPaper.invisible)
        assertEquals(0.3f, darkPaper.tile.alpha, 0.001f)

        val blank = Ink.ink(normalTile(alpha = 0f), darkPaper = true)
        assertTrue(blank.invisible)
        assertEquals(InkTone.LIGHT_ON_DARK, blank.tone)
    }

    /** ⑪ 统计与输入一致：格数、标记次数、平均 alpha、压暗与可见格数逐项对账。 */
    @Test
    fun `stats match recorded inputs`() {
        val tile = normalTile(alpha = 0.3f)
        val grid = Tiling.tiles(tile, 360f, 600f)
        val phase = Seamless.seamPhase(tile, 0)
        val origins = listOf(
            TileOrigin(0f, 0f),
            TileOrigin(80f, 0f),
            TileOrigin(200f, 0f),
        )
        val rects = listOf(
            TextRect(0f, 0f, 64f, 64f),
            TextRect(80f, 0f, 20f, 64f),
        )
        val guardResult = Guard.guard(tile, origins, rects, floorAlpha = 0.06f)
        val inked = Ink.ink(tile, darkPaper = false)

        val stats = WaterprintStats()
        stats.recordTile(tile)
        stats.recordGrid(grid)
        stats.recordSeam(phase)
        stats.recordGuard(guardResult)
        stats.recordInked(inked)
        val snap = stats.snapshot()

        assertEquals(grid.origins.size, snap.slotCount)
        assertEquals(0, snap.invalidCount)
        assertEquals(0, snap.tooDenseCount)
        assertEquals(0, snap.clampedCount)
        assertEquals(0, snap.overCapCount)
        assertEquals(0, snap.roundedCount)
        assertEquals(0, snap.noTextCount)
        assertEquals(0, snap.leakedCount)
        assertEquals(1, snap.hiddenCount)
        assertEquals(1, snap.suppressedSlotCount)
        assertEquals(0, snap.invisibleCount)
        assertEquals(2, snap.visibleSlotCount)

        val expectedAlpha = (0f + 0.06f + 0.3f) / 3.0
        val averageAlpha = assertNotNull(snap.averageAlpha)
        assertEquals(expectedAlpha, averageAlpha, 0.001)
    }
}
