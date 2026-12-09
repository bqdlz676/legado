package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * 字源形变（Y-04）纯 JVM 单测：点集等长、25 组字形非空、未知字兜底、时长常量、
 * 减少动效终态帧、插值端点与退化笔画兜底。不触 Compose / Android 图形类。
 */
class EtymologyMorphTest {

    private val builtinChars = listOf("日", "月", "山", "水", "人")

    private fun approx(a: Float, b: Float) = abs(a - b) < 1e-5f

    @Test
    fun `重采样后两点集长度一致且等于约定段数 端点保留`() {
        val short = listOf(
            EtymologyPoint(100f, 100f), EtymologyPoint(500f, 300f), EtymologyPoint(900f, 200f),
        )
        val long = listOf(
            EtymologyPoint(0f, 0f), EtymologyPoint(200f, 120f), EtymologyPoint(400f, 80f),
            EtymologyPoint(600f, 260f), EtymologyPoint(800f, 180f), EtymologyPoint(1000f, 300f),
        )

        val resampledShort = EtymologyGlyphs.resampleStroke(short, EtymologyTokens.RESAMPLE_POINTS)
        val resampledLong = EtymologyGlyphs.resampleStroke(long, EtymologyTokens.RESAMPLE_POINTS)

        assertEquals(EtymologyTokens.RESAMPLE_POINTS, resampledShort.size)
        assertEquals(EtymologyTokens.RESAMPLE_POINTS, resampledLong.size)
        assertEquals(resampledShort.size, resampledLong.size)
        // 弧长采样保留起终点，形变时首尾不漂移。
        assertTrue(approx(resampledShort.first().x, short.first().x))
        assertTrue(approx(resampledShort.first().y, short.first().y))
        assertTrue(approx(resampledShort.last().x, short.last().x))
        assertTrue(approx(resampledShort.last().y, short.last().y))
    }

    @Test
    fun `五字五体共 25 组都能取到非空点集 且每笔重采样达标`() {
        assertEquals(5, builtinChars.size)
        assertEquals(5, EtymologyTokens.STAGE_NAMES.size)

        builtinChars.forEach { char ->
            repeat(EtymologyTokens.STAGE_NAMES.size) { stage ->
                val glyph = EtymologyGlyphs.glyphFor(char, stage)
                assertTrue("[$char 体$stage] 笔画集不应为空", glyph.isNotEmpty())
                glyph.forEachIndexed { strokeIndex, stroke ->
                    assertTrue("[$char 体$stage 笔$strokeIndex] 笔画不应为空", stroke.isNotEmpty())
                }
                val resampled = EtymologyGlyphs.resampleGlyph(glyph)
                assertEquals(glyph.size, resampled.size)
                resampled.forEach { stroke ->
                    assertEquals(EtymologyTokens.RESAMPLE_POINTS, stroke.size)
                    assertTrue(stroke.all { !it.x.isNaN() && !it.y.isNaN() })
                }
            }
        }
    }

    @Test
    fun `未知字符命中兜底日字集 空串与纯空白同样回落`() {
        assertEquals("日", EtymologyGlyphs.resolveChar("龘"))
        assertEquals("日", EtymologyGlyphs.resolveChar(""))
        assertEquals("日", EtymologyGlyphs.resolveChar("   "))
        assertFalse(EtymologyGlyphs.isKnown("龘"))
        assertFalse(EtymologyGlyphs.isKnown(""))
        assertTrue(EtymologyGlyphs.isKnown("月"))

        repeat(EtymologyTokens.STAGE_NAMES.size) { stage ->
            assertEquals(
                EtymologyGlyphs.glyphFor("日", stage),
                EtymologyGlyphs.glyphFor("龘", stage),
            )
        }
    }

    @Test
    fun `动画时长常量等于 400 毫秒 重采样段数冻结`() {
        assertEquals(400, EtymologyTokens.MORPH_DURATION_MS)
        assertEquals(64, EtymologyTokens.RESAMPLE_POINTS)
    }

    @Test
    fun `reduceMotion 分支返回终态帧 普通分支从起态起 体序越界夹紧`() {
        val terminal = EtymologyGlyphs.resolveFrame(reduceMotion = true, targetStage = 3)
        assertEquals(3, terminal.stage)
        assertTrue("减少动效应直接落终态帧 progress=1", approx(terminal.progress, 1f))

        val initial = EtymologyGlyphs.resolveFrame(reduceMotion = false, targetStage = 3)
        assertEquals(3, initial.stage)
        assertTrue("普通分支应从起态 progress=0 起", approx(initial.progress, 0f))

        assertEquals(EtymologyTokens.STAGE_NAMES.lastIndex, EtymologyGlyphs.resolveFrame(true, 99).stage)
        assertEquals(0, EtymologyGlyphs.resolveFrame(false, -1).stage)
    }

    @Test
    fun `逐点插值 t=0 起态 t=1 终态 中点坐标居中`() {
        val from = listOf(EtymologyPoint(0f, 0f), EtymologyPoint(100f, 200f))
        val to = listOf(EtymologyPoint(200f, 400f), EtymologyPoint(300f, 600f))

        val atStart = EtymologyGlyphs.interpolateStroke(from, to, 0f)
        val atEnd = EtymologyGlyphs.interpolateStroke(from, to, 1f)
        val atHalf = EtymologyGlyphs.interpolateStroke(from, to, 0.5f)

        assertTrue(approx(atStart[0].x, from[0].x) && approx(atStart[0].y, from[0].y))
        assertTrue(approx(atEnd[1].x, to[1].x) && approx(atEnd[1].y, to[1].y))
        assertTrue(approx(atHalf[0].x, 100f) && approx(atHalf[0].y, 200f))
        assertTrue(approx(atHalf[1].x, 200f) && approx(atHalf[1].y, 400f))
    }

    @Test
    fun `退化笔画 单点 空集 共线点 不崩溃且长度达标`() {
        val single = EtymologyGlyphs.resampleStroke(listOf(EtymologyPoint(500f, 500f)), EtymologyTokens.RESAMPLE_POINTS)
        assertEquals(EtymologyTokens.RESAMPLE_POINTS, single.size)
        assertTrue(single.all { approx(it.x, 500f) && approx(it.y, 500f) })

        val empty = EtymologyGlyphs.resampleStroke(emptyList(), EtymologyTokens.RESAMPLE_POINTS)
        assertEquals(EtymologyTokens.RESAMPLE_POINTS, empty.size)
        assertTrue(empty.all { !it.x.isNaN() && !it.y.isNaN() })

        val flat = EtymologyGlyphs.resampleStroke(
            listOf(EtymologyPoint(100f, 100f), EtymologyPoint(100f, 100f), EtymologyPoint(100f, 100f)),
            EtymologyTokens.RESAMPLE_POINTS,
        )
        assertEquals(EtymologyTokens.RESAMPLE_POINTS, flat.size)
        assertTrue(flat.all { !it.x.isNaN() && !it.y.isNaN() })
    }
}
