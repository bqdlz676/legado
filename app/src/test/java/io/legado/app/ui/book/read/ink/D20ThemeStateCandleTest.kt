package io.legado.app.ui.book.read.ink

import io.legado.app.help.candlelight.CandlelightAmbience
import io.legado.app.help.candlelight.CandlelightAxis
import io.legado.app.help.candlelight.CandlelightParams
import io.legado.app.help.candlelight.CandlelightTuning
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 烛光观感 · 状态层单测（纯 JVM；与基线 `D20ThemeStateTest` 同构，构造方式一致）。
 *
 * 判的是"状态层守不守规矩"，不是像素：
 *  - 步进 → 夹取 → 落偏好一条链；
 *  - 切主题**不改写**用户三参数（读数取原值，门禁只在有效值上做）；
 *  - 暗色 / 纯黑有效参数整层关闭、亮度也归零（渲染层据此早退）；
 *  - 自适应档在亮环境把有效亮度压到一半；环境亮度非法值落 0、不落盘。
 */
class D20ThemeStateCandleTest {

    private val eps = 1e-4f

    private fun userParams(b: Float, w: Float, v: Float): CandlelightParams =
        CandlelightParams.normalize(true, b, w, v, CandlelightParams.DEFAULT_GRAIN)

    @Test
    fun `步进夹在 0 到 1 并逐次落偏好`() {
        val persisted = mutableListOf<CandlelightParams>()
        val state = D20ThemeState(
            initial = ReaderTheme.PAPER_WHITE,
            initialCandle = userParams(0.6f, 0.5f, 0.5f),
            onPersistCandle = { persisted.add(it) },
        )
        state.stepCandle(CandlelightAxis.WARMTH, CandlelightTuning.STEP)
        assertEquals(0.6f, state.candle.warmth, eps)
        assertEquals(1, persisted.size)
        repeat(20) { state.stepCandle(CandlelightAxis.WARMTH, CandlelightTuning.STEP) }
        assertEquals(1f, state.candle.warmth, eps)
        repeat(30) { state.stepCandle(CandlelightAxis.WARMTH, -CandlelightTuning.STEP) }
        assertEquals(0f, state.candle.warmth, eps)
        // 其它轴不被带动
        assertEquals(0.6f, state.candle.brightness, eps)
        assertEquals(0.5f, state.candle.vignette, eps)
    }

    @Test
    fun `同值不重复落盘`() {
        val persisted = mutableListOf<CandlelightParams>()
        val state = D20ThemeState(
            initial = ReaderTheme.PAPER_WHITE,
            initialCandle = userParams(0.6f, 0.5f, 0.5f),
            onPersistCandle = { persisted.add(it) },
        )
        state.setCandle(state.candle)
        assertEquals(0, persisted.size)
        state.setCandle(userParams(0.7f, 0.5f, 0.5f))
        assertEquals(1, persisted.size)
    }

    @Test
    fun `切主题不改写用户三参数`() {
        val state = D20ThemeState(
            initial = ReaderTheme.PAPER_WHITE,
            initialCandle = userParams(0.2f, 0.8f, 0.9f),
        )
        state.select(ReaderTheme.DARK)
        assertEquals(0.2f, state.candle.brightness, eps)
        assertEquals(0.8f, state.candle.warmth, eps)
        assertEquals(0.9f, state.candle.vignette, eps)
        state.select(ReaderTheme.PAPER_WHITE)
        // 切回纸白，有效值原样回来（不是被门禁改过的残留值）
        val back = state.candleFor()
        assertEquals(0.2f, back.brightness, eps)
        assertEquals(0.8f, back.warmth, eps)
        assertEquals(0.9f, back.vignette, eps)
    }

    @Test
    fun `暗色与纯黑有效参数整层关闭`() {
        val state = D20ThemeState(
            initial = ReaderTheme.DARK,
            initialCandle = userParams(1f, 1f, 1f),
        )
        listOf(ReaderTheme.DARK, ReaderTheme.PURE_BLACK).forEach { theme ->
            val p = state.candleFor(theme)
            assertFalse("${theme.label} 应整层关闭烛光", p.enabled)
            assertEquals(0f, p.brightness, eps)
            assertEquals(0f, p.vignette, eps)
        }
    }

    @Test
    fun `纸白护眼烛光三档有效参数有光`() {
        val state = D20ThemeState(
            initial = ReaderTheme.PAPER_WHITE,
            initialCandle = userParams(0.6f, 0.5f, 0.5f),
        )
        listOf(ReaderTheme.PAPER_WHITE, ReaderTheme.EYE_CARE, ReaderTheme.CANDLELIGHT).forEach { theme ->
            val p = state.candleFor(theme)
            assertTrue("${theme.label} 应出光", p.enabled)
            assertTrue(p.brightness > 0f)
            assertTrue(p.vignette > 0f)
            // 三档光源主题不该顺手改暖度（0.5 是入参），否则"门禁"变成了"重设参数"。
            assertEquals(0.5f, p.warmth, eps)
        }
    }

    @Test
    fun `缺省为固定档，环境亮度不影响有效亮度`() {
        val state = D20ThemeState(initial = ReaderTheme.PAPER_WHITE, initialCandle = userParams(0.8f, 0.5f, 0.5f))
        assertEquals(CandlelightAmbience.FIXED, state.ambience)
        state.setAmbientLevel(1f)
        assertEquals(0.8f, state.candleFor().brightness, eps)
    }

    @Test
    fun `自适应档在亮环境把有效亮度压到一半`() {
        val persisted = mutableListOf<CandlelightAmbience>()
        val state = D20ThemeState(
            initial = ReaderTheme.PAPER_WHITE,
            initialCandle = userParams(0.8f, 0.5f, 0.5f),
            onPersistAmbience = { persisted.add(it) },
        )
        state.setAmbience(CandlelightAmbience.ADAPTIVE)
        assertEquals(listOf(CandlelightAmbience.ADAPTIVE), persisted)
        state.setAmbience(CandlelightAmbience.ADAPTIVE)
        assertEquals("同值不重复落盘", 1, persisted.size)

        state.setAmbientLevel(1f)
        assertEquals(0.4f, state.candleFor().brightness, eps)
        state.setAmbientLevel(0f)
        assertEquals(0.8f, state.candleFor().brightness, eps)
        state.setAmbientLevel(0.5f)
        assertEquals(0.6f, state.candleFor().brightness, eps)
        // 暖度不随环境光变（色温不是强度）
        assertEquals(0.5f, state.candleFor().warmth, eps)
    }

    @Test
    fun `环境亮度夹到 0 到 1，非法值落 0`() {
        val state = D20ThemeState(
            initial = ReaderTheme.PAPER_WHITE,
            initialCandle = userParams(0.8f, 0.5f, 0.5f),
            initialAmbience = CandlelightAmbience.ADAPTIVE,
        )
        state.setAmbientLevel(9f)
        assertEquals(1f, state.ambientLevel, eps)
        state.setAmbientLevel(-9f)
        assertEquals(0f, state.ambientLevel, eps)
        state.setAmbientLevel(Float.NaN)
        assertEquals(0f, state.ambientLevel, eps)
        assertEquals(0.8f, state.candleFor().brightness, eps)
    }

    @Test
    fun `复原回缺省档且落偏好`() {
        val persisted = mutableListOf<CandlelightParams>()
        val state = D20ThemeState(
            initial = ReaderTheme.PAPER_WHITE,
            initialCandle = userParams(0.1f, 0.1f, 0.1f),
            onPersistCandle = { persisted.add(it) },
        )
        state.resetCandle()
        assertEquals(CandlelightTuning.DEFAULT, state.candle)
        assertEquals(1, persisted.size)
    }

    @Test
    fun `选预设只改三参数不动环境光档`() {
        // 预设按钮最容易顺手把"环境光档"一起改掉：那等于用户调亮度却偷偷换了自适应策略。
        // 这里钉死：setCandle 只写 params，ambience 原样保留，且落盘一次。
        val persisted = mutableListOf<CandlelightParams>()
        val state = D20ThemeState(
            initial = ReaderTheme.PAPER_WHITE,
            initialCandle = userParams(0.1f, 0.1f, 0.1f),
            initialAmbience = CandlelightAmbience.ADAPTIVE,
            onPersistCandle = { persisted.add(it) },
        )
        val preset = CandlelightTuning.PRESETS.first { it.name == "浓烛" }
        state.setCandle(preset.params)
        assertEquals(preset.params, state.candle)
        assertEquals(CandlelightAmbience.ADAPTIVE, state.ambience)
        assertEquals(1, persisted.size)
    }

    // —— 总开关（第 7 波 D57）——

    @Test
    fun `关掉总开关按串契约清零三轴并保留暖度`() {
        val persisted = mutableListOf<CandlelightParams>()
        val state = D20ThemeState(
            initial = ReaderTheme.PAPER_WHITE,
            initialCandle = userParams(0.8f, 0.3f, 0.9f),
            onPersistCandle = { persisted.add(it) },
        )
        state.setCandleEnabled(false)
        assertEquals(false, state.candle.enabled)
        assertEquals(0f, state.candle.brightness, eps)
        assertEquals(0f, state.candle.vignette, eps)
        assertEquals(0f, state.candle.grain, eps)
        // 暖度按 normalize(enabled=false) 的既有语义保留 0.5，不是 0.3 —— 这是契约不是笔误。
        assertEquals(0.5f, state.candle.warmth, eps)
        assertEquals(1, persisted.size)
    }

    @Test
    fun `再打开总开关回标准档而不是恢复上次的值`() {
        val state = D20ThemeState(
            initial = ReaderTheme.PAPER_WHITE,
            initialCandle = userParams(0.8f, 0.3f, 0.9f),
        )
        state.setCandleEnabled(false)
        state.setCandleEnabled(true)
        assertEquals(true, state.candle.enabled)
        assertEquals(CandlelightTuning.DEFAULT, state.candle)
    }

    @Test
    fun `总开关同值不重复落盘`() {
        val persisted = mutableListOf<CandlelightParams>()
        val state = D20ThemeState(
            initial = ReaderTheme.PAPER_WHITE,
            initialCandle = userParams(0.6f, 0.5f, 0.5f),
            onPersistCandle = { persisted.add(it) },
        )
        state.setCandleEnabled(true)
        assertEquals(0, persisted.size)
        state.setCandleEnabled(false)
        state.setCandleEnabled(false)
        assertEquals(1, persisted.size)
    }

    /**
     * D87（`关态环境光语义.md` 推荐 S1）：总开关只动三参数键，**不碰环境光档**。
     * 环境光是"策略偏好"（要不要跟随系统亮度），不是轴值；关掉烛光不该把它一起清掉，
     * 否则再打开时会静默从自适应退回固定档，用户会以为"我设过的没了"。
     */
    @Test
    fun `关总开关不动环境光档 也不写环境光键`() {
        val persistedAmbience = mutableListOf<CandlelightAmbience>()
        val state = D20ThemeState(
            initial = ReaderTheme.CANDLELIGHT,
            initialCandle = userParams(0.8f, 0.7f, 0.9f),
            initialAmbience = CandlelightAmbience.ADAPTIVE,
            onPersistAmbience = { persistedAmbience.add(it) },
        )
        state.setCandleEnabled(false)
        assertEquals(CandlelightAmbience.ADAPTIVE, state.ambience)
        assertEquals(0, persistedAmbience.size)
        state.setCandleEnabled(true)
        assertEquals(CandlelightAmbience.ADAPTIVE, state.ambience)
        assertEquals(0, persistedAmbience.size)
    }
}
