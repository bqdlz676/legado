package io.legado.app.help.candlelight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 颗粒分桶量化的钉死测试。
 *
 * 这条口径存在的唯一理由是性能（把每帧上万次 drawCircle 压成 12 次 drawPoints），
 * 所以测试要钉的是三件事：**索引永不越界**、**量化误差有上界**、**退化输入不产生 NaN 索引**。
 */
class CandlelightGrainQuantizeTest {

    private val maxAlpha = 0.05f
    private val minRadius = 1f
    private val maxRadius = 1.6f
    private val eps = 1e-6f

    @Test
    fun `桶数等于 alpha 档乘半径档`() {
        assertEquals(6, CandlelightGrainQuantize.ALPHA_LEVELS)
        assertEquals(2, CandlelightGrainQuantize.RADIUS_LEVELS)
        assertEquals(12, CandlelightGrainQuantize.BUCKET_COUNT)
    }

    @Test
    fun `任意输入都落在 0 until 桶数 之内`() {
        val alphas = listOf(0f, 0.0001f, 0.0083f, 0.0499f, 0.05f, 0.9f, -1f)
        val radii = listOf(1f, 1.15f, 1.3f, 1.6f, 0.5f, 9f)
        for (a in alphas) {
            for (r in radii) {
                val idx = CandlelightGrainQuantize.bucketIndex(a, maxAlpha, r, minRadius, maxRadius)
                assertTrue("idx=$idx a=$a r=$r", idx in 0 until CandlelightGrainQuantize.BUCKET_COUNT)
            }
        }
    }

    @Test
    fun `最浓 alpha 落在最后一档且不越界`() {
        // 浮点 1.0 × 6 == 6 会越界，必须夹到 5。
        assertEquals(
            CandlelightGrainQuantize.ALPHA_LEVELS - 1,
            CandlelightGrainQuantize.alphaLevel(maxAlpha, maxAlpha),
        )
        assertEquals(0, CandlelightGrainQuantize.alphaLevel(0f, maxAlpha))
    }

    @Test
    fun `alpha 档随 alpha 单调不减`() {
        var prev = 0
        var a = 0f
        while (a <= maxAlpha) {
            val level = CandlelightGrainQuantize.alphaLevel(a, maxAlpha)
            assertTrue("a=$a level=$level prev=$prev", level >= prev)
            prev = level
            a += 0.001f
        }
        assertEquals(CandlelightGrainQuantize.ALPHA_LEVELS - 1, prev)
    }

    @Test
    fun `alpha 量化误差不超过半档`() {
        val tolerance = maxAlpha / (2f * CandlelightGrainQuantize.ALPHA_LEVELS)
        var a = 0f
        while (a <= maxAlpha) {
            val idx = CandlelightGrainQuantize.bucketIndex(a, maxAlpha, minRadius, minRadius, maxRadius)
            val drawn = CandlelightGrainQuantize.bucketAlpha(idx, maxAlpha)
            // 桶中心与真值最多差半档；端点档（0 / 满）按中心取值，误差同样在半档内。
            assertTrue("a=$a drawn=$drawn tol=$tolerance", kotlin.math.abs(drawn - a) <= tolerance + eps)
            a += 0.0005f
        }
    }

    @Test
    fun `半径两档按取值域线性划分`() {
        assertEquals(0, CandlelightGrainQuantize.radiusLevel(minRadius, minRadius, maxRadius))
        assertEquals(1, CandlelightGrainQuantize.radiusLevel(maxRadius, minRadius, maxRadius))
        assertEquals(0, CandlelightGrainQuantize.radiusLevel(1.2f, minRadius, maxRadius))
        assertEquals(1, CandlelightGrainQuantize.radiusLevel(1.4f, minRadius, maxRadius))
        // 越界也夹回有效档
        assertEquals(0, CandlelightGrainQuantize.radiusLevel(0f, minRadius, maxRadius))
        assertEquals(1, CandlelightGrainQuantize.radiusLevel(99f, minRadius, maxRadius))
    }

    @Test
    fun `退化输入不产生非法索引与 NaN 颜色`() {
        // maxAlpha = 0（grain = 0）时一律落最淡档，且桶 alpha 必须是 0
        assertEquals(0, CandlelightGrainQuantize.alphaLevel(0.03f, 0f))
        assertEquals(0f, CandlelightGrainQuantize.bucketAlpha(3, 0f), eps)
        // NaN / Infinity 兜底
        assertEquals(0, CandlelightGrainQuantize.alphaLevel(Float.NaN, maxAlpha))
        assertEquals(0, CandlelightGrainQuantize.alphaLevel(Float.POSITIVE_INFINITY, 0f))
        assertEquals(0, CandlelightGrainQuantize.radiusLevel(Float.NaN, minRadius, maxRadius))
        assertEquals(minRadius, CandlelightGrainQuantize.bucketRadius(7, minRadius, minRadius), eps)
    }

    @Test
    fun `桶索引与桶参数互相自洽`() {
        val alphaLevels = CandlelightGrainQuantize.ALPHA_LEVELS
        val radiusLevels = CandlelightGrainQuantize.RADIUS_LEVELS
        var lastAlpha = -1f
        for (i in 0 until CandlelightGrainQuantize.BUCKET_COUNT) {
            val a = CandlelightGrainQuantize.bucketAlpha(i, maxAlpha)
            val r = CandlelightGrainQuantize.bucketRadius(i, minRadius, maxRadius)
            assertTrue("alpha 桶应随索引单调不减: i=$i a=$a", a >= lastAlpha - eps)
            lastAlpha = a
            assertTrue("r=$r 应落在取值域内", r >= minRadius - eps && r <= maxRadius + eps)
            // 桶中心回代必须落到自己这一桶（alpha 与半径两维都要自洽）
            assertEquals(i / radiusLevels, CandlelightGrainQuantize.alphaLevel(a, maxAlpha))
            assertEquals(i % radiusLevels, CandlelightGrainQuantize.radiusLevel(r, minRadius, maxRadius))
            assertTrue(i in 0 until alphaLevels * radiusLevels)
        }
    }
}
