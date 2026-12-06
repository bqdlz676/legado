package io.legado.app.core.skindeepen

import io.legado.app.core.skindeepen.texture.TextureKind
import io.legado.app.core.skindeepen.texture.TextureResolver
import io.legado.app.core.skindeepen.texture.TextureStatsRecorder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 材质叠加参数单测（纯 JVM，不依赖 Android / Compose 运行时）。
 * 锁定：三类材质成表、透明度 / 颗粒钳 [0,1]、同标识确定性、空白标识兜底留痕、
 * 键名反查、区间口径、时刻戳透传、画像累计。
 */
class TextureTest {

    private val nowMs: Long = 1733625600000L

    @Test
    fun `three kinds resolved in fixed order`() {
        // 主路径：纸纹 / 绢纹 / 墨晕三类依次落地，类别枚举回源一致。
        val profile = TextureResolver.resolve("xuexuan-paper", nowMs)
        assertEquals("材质参数 3 条", 3, profile.params.size)
        assertEquals("首类纸纹", TextureKind.PAPER, profile.params[0].kind)
        assertEquals("次类绢纹", TextureKind.SILK, profile.params[1].kind)
        assertEquals("末类墨晕", TextureKind.INK, profile.params[2].kind)
    }

    @Test
    fun `opacity and grain clamped within zero one`() {
        // 钳位口径：两类参数全部落在 [0,1]，不进渲染层越界值。
        val profile = TextureResolver.resolve("night-ink", nowMs)
        profile.params.forEach { p ->
            assertTrue("透明度在 [0,1]: ${p.opacity}", p.opacity in 0.0..1.0)
            assertTrue("颗粒在 [0,1]: ${p.grain}", p.grain in 0.0..1.0)
        }
    }

    @Test
    fun `same skin id resolves identical params deterministically`() {
        // 确定性：同标识两次解析，透明度 / 颗粒逐类相等；不读时钟随机源。
        val first = TextureResolver.resolve("silk-bound", nowMs)
        val second = TextureResolver.resolve("silk-bound", nowMs)
        first.params.zip(second.params).forEach { (a, b) ->
            assertEquals("类别一致", a.kind, b.kind)
            assertEquals("透明度一致", a.opacity, b.opacity, 1e-12)
            assertEquals("颗粒一致", a.grain, b.grain, 1e-12)
        }
    }

    @Test
    fun `blank skin id falls back to default seed`() {
        // 边界·空白：标识折叠后为空，回落默认种子，fallback 留痕，不出空轮廓。
        val profile = TextureResolver.resolve("   ", nowMs)
        assertTrue("标记兜底", profile.fallback)
        assertEquals("种子回源默认", TextureResolver.FALLBACK_SEED, profile.params.first().seedKey)
    }

    @Test
    fun `non blank skin id keeps original folded seed`() {
        // 正式标识：不走兜底，seedKey 回源到折叠后的原标识。
        val profile = TextureResolver.resolve("  green-bamboo  ", nowMs)
        assertFalse("非兜底", profile.fallback)
        assertEquals("种子回源原标识", "green-bamboo", profile.params.first().seedKey)
    }

    @Test
    fun `kind from key matches case insensitively and unknown null`() {
        // 键名反查：忽略大小写；未知键返回 null，由上层落兜底，不猜最近档。
        assertEquals("键名反查", TextureKind.PAPER, TextureKind.fromKey("paper"))
        assertEquals("大写反查", TextureKind.INK, TextureKind.fromKey("INK"))
        assertNull("未知键落空", TextureKind.fromKey("gloss"))
        assertNull("空键落空", TextureKind.fromKey(""))
    }

    @Test
    fun `params stay inside suggested ranges`() {
        // 区间口径：散列先落建议区间，再钳 [0,1]；纸纹不压到全透、颗粒不顶满。
        val profile = TextureResolver.resolve("warm-rice", nowMs)
        profile.params.forEach { p ->
            assertTrue("透明度高于下界", p.opacity >= 0.15 - 1e-12)
            assertTrue("透明度低于上界", p.opacity <= 0.90 + 1e-12)
            assertTrue("颗粒高于下界", p.grain >= 0.10 - 1e-12)
            assertTrue("颗粒低于上界", p.grain <= 0.90 + 1e-12)
        }
    }

    @Test
    fun `resolved timestamp passes through unchanged`() {
        // 时刻戳：内核不读系统钟，调用方传入的 nowMs 原样回传。
        val profile = TextureResolver.resolve("stamp", nowMs)
        assertEquals("时刻戳透传", nowMs, profile.resolvedAt)
    }

    @Test
    fun `recorder accumulates rounds resolved and fallback`() {
        // 画像累计：正式 / 兜底两轮分别计数，每轮三类材质参数计入 resolved。
        val recorder = TextureStatsRecorder()
        recorder.record(TextureResolver.resolve("formal", nowMs))
        recorder.record(TextureResolver.resolve("", nowMs))
        val stats = recorder.snapshot()
        assertEquals("累计两轮", 2, stats.rounds)
        assertEquals("参数累计 6 条", 6, stats.resolvedCount)
        assertEquals("兜底累计 1 轮", 1, stats.fallbackCount)
    }

    @Test
    fun `different seeds derive non empty distinct seeds`() {
        // 边界对照：两个不同标识各自落地，种子回源互不串用。
        val a = TextureResolver.resolve("plum", nowMs)
        val b = TextureResolver.resolve("orchid", nowMs)
        assertEquals("A 种子", "plum", a.params.first().seedKey)
        assertEquals("B 种子", "orchid", b.params.first().seedKey)
        assertFalse("两份轮廓种子不同", a.params.first().seedKey == b.params.first().seedKey)
    }
}
