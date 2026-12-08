package io.legado.app.core.theme

import io.legado.app.core.theme.ThemeTokenDeriveContract.Contract
import io.legado.app.core.theme.ThemeTokenDeriveContract.TokenDeriveOutcome
import io.legado.app.core.theme.ThemeTokenDeriveContract.TokenMode
import io.legado.app.core.theme.ThemeTokenDeriveContract.TokenRole
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 主题令牌派生与对比度自修正单测（纯 JVM，不依赖 Android / Compose 运行时）。
 * 锁定：阶梯数量即令牌数量；暗套反转方向；达标不走修正；不足沿明度轴自动修正；用尽登记降级项；
 * 强调与前景拉开区分度；越界 / 空阶梯 / 阈值越界 / 步数 0 显式拒绝；同输入两次逐项相等。
 */
class ThemeTokenDeriveTest {

    private val whiteBg = Triple(255, 255, 255) // 亮纸底色：纯白，亮色档主路径参照。
    private val darkBg = Triple(20, 20, 22) // 夜读底色：近黑偏冷，暗色档主路径参照。
    private val grayBg = Triple(128, 128, 128) // 中灰底色：两端端点对比有限，用于用尽降级场景。
    private val inkSeed = Triple(38, 38, 42) // 深墨种子：亮色纸本起步即高对比。
    private val paleSeed = Triple(205, 205, 209) // 浅灰种子：对白纸对比不足，触发自修正。
    private val defaultLadder = listOf(0.0, 0.25, 0.5, 0.75, 1.0) // 0 = 前景端，1 = 底色端。

    private fun derive(
        seed: Triple<Int, Int, Int> = inkSeed,
        bg: Triple<Int, Int, Int>? = whiteBg,
        mode: TokenMode? = TokenMode.LIGHT,
        ladder: List<Double> = defaultLadder,
        minContrast: Double = 3.0,
        maxSteps: Int = Contract.DEFAULT_MAX_STEPS,
    ) = Contract.derive(seed, bg, mode, ladder, minContrast, maxSteps)

    private fun requireDerived(o: TokenDeriveOutcome): TokenDeriveOutcome.Derived {
        assertEquals("应派生成功，实得 $o", true, o is TokenDeriveOutcome.Derived); return o as TokenDeriveOutcome.Derived
    }

    private fun requirePartial(o: TokenDeriveOutcome): TokenDeriveOutcome.Partial {
        assertEquals("应部分降级，实得 $o", true, o is TokenDeriveOutcome.Partial); return o as TokenDeriveOutcome.Partial
    }

    private fun requireDegraded(o: TokenDeriveOutcome): TokenDeriveOutcome.Degraded {
        assertEquals("应整表降级，实得 $o", true, o is TokenDeriveOutcome.Degraded); return o as TokenDeriveOutcome.Degraded
    }

    private fun requireInsufficient(o: TokenDeriveOutcome): TokenDeriveOutcome.InsufficientData {
        assertEquals("应数据不足，实得 $o", true, o is TokenDeriveOutcome.InsufficientData)
        return o as TokenDeriveOutcome.InsufficientData
    }

    @Test
    fun `ladder length equals token count and roles cycle`() {
        // 阶梯数量：令牌数严格等于阶梯长度；五角色按序循环，序号 5 回到前景。
        val ladder = listOf(0.0, 0.2, 0.4, 0.6, 0.8, 1.0)
        val derived = requireDerived(derive(ladder = ladder, minContrast = 1.0))
        assertEquals("令牌数等于阶梯长度", ladder.size, derived.tokens.tokens.size)
        assertEquals("序号 0 为前景", TokenRole.FOREGROUND, derived.tokens.tokens[0].role)
        assertEquals("序号 4 为强调", TokenRole.ACCENT, derived.tokens.tokens[4].role)
        assertEquals("序号 5 循环回前景", TokenRole.FOREGROUND, derived.tokens.tokens[5].role)
    }

    @Test
    fun `dark mode reverses ladder lightness direction`() {
        // 暗套反转：亮色前景明度低于填充；暗色前景明度高于填充（方向相对底色端反转）。
        val light = requireDerived(derive(mode = TokenMode.LIGHT, minContrast = 1.0))
        val dark = requireDerived(derive(bg = darkBg, mode = TokenMode.DARK, minContrast = 1.0))
        val lightFg = light.tokens.tokens.first { it.role == TokenRole.FOREGROUND }
        val lightFill = light.tokens.tokens.first { it.role == TokenRole.FILL }
        val darkFg = dark.tokens.tokens.first { it.role == TokenRole.FOREGROUND }
        val darkFill = dark.tokens.tokens.first { it.role == TokenRole.FILL }
        assertTrue("亮色前景明度低于填充", lightFg.lightness < lightFill.lightness - Contract.EPS)
        assertTrue("暗色前景明度高于填充", darkFg.lightness > darkFill.lightness + Contract.EPS)
    }

    @Test
    fun `compliant tokens pass threshold without fix`() {
        // 主路径·达标：深墨对白纸对比充足，一次派生即达标，修正记录为空。
        val derived = requireDerived(derive(minContrast = 1.0))
        assertEquals("达标路径修正记录为空", 0, derived.fixes.size)
        val fg = derived.tokens.tokens.first { it.role == TokenRole.FOREGROUND }
        assertTrue("前景对比落在 [1,21]", fg.contrast in 1.0..21.0)
        assertTrue("深墨前景对比 ≥ 4.5", fg.contrast >= 4.5 - Contract.EPS)
        assertEquals("达标令牌未走修正", false, fg.corrected)
    }

    @Test
    fun `subthreshold token auto corrected along lightness axis`() {
        // 不足自动修正：浅灰种子对白纸低于 4.5，沿明度轴压暗后达标；修正记录非空。
        val derived = requireDerived(derive(seed = paleSeed, minContrast = 4.5, maxSteps = 12))
        assertTrue("应产生修正记录", derived.fixes.isNotEmpty())
        val fix = derived.fixes.first()
        assertTrue("修正后对比回到下限以上", fix.afterContrast >= 4.5 - Contract.EPS)
        assertTrue("修正前对比低于下限", fix.beforeContrast < 4.5 - Contract.EPS)
        assertTrue("修正消耗步数大于 0", fix.stepsUsed > 0)
        val token = derived.tokens.tokens[fix.index]
        assertEquals("令牌标记已修正", true, token.corrected)
        assertTrue("修正前后色值不同", fix.fromArgb != fix.toArgb)
    }

    @Test
    fun `correction step boundary exhausted registers degraded item`() {
        // 修正步进边界：中灰底色端点极限对比仍低于 7.0，12 步用尽仍不达标，降级项逐条登记 Partial。
        val partial = requirePartial(
            derive(seed = Triple(120, 120, 120), bg = grayBg, minContrast = 7.0, maxSteps = 12),
        )
        assertTrue("降级项非空", partial.unfixed.isNotEmpty())
        assertTrue("理由须说明未达标", partial.reason.contains("未达标"))
        val fg = partial.unfixed.first { it.role == TokenRole.FOREGROUND }
        assertTrue("用尽后对比仍低于下限", fg.token.contrast < 7.0 - Contract.EPS)
        assertEquals("用尽步数即步进上限", 12, fg.exhaustedSteps)
    }

    @Test
    fun `exhausted tokens carry role index and gap reason`() {
        // 降级登记：端点对比仍低于 5.5，两步用尽；降级项带角色 / 序号 / 缺口理由，不伪装达标。
        val partial = requirePartial(
            derive(seed = Triple(120, 120, 120), bg = grayBg, minContrast = 5.5, maxSteps = 2),
        )
        assertTrue("降级项非空", partial.unfixed.isNotEmpty())
        partial.unfixed.forEach {
            assertTrue("降级项对比低于下限", it.token.contrast < 5.5 - Contract.EPS)
            assertEquals("用尽步数即步进上限", 2, it.exhaustedSteps)
            assertTrue("降级理由非空", it.reason.isNotEmpty())
            assertTrue("序号回推阶梯位置", it.index in defaultLadder.indices)
        }
    }

    @Test
    fun `accent token distinguishable from foreground`() {
        // 强调区分度：强调角色抬饱和、色值与前景不同，不与灰阶混成一色。
        val derived = requireDerived(derive(minContrast = 1.0))
        val fg = derived.tokens.tokens.first { it.role == TokenRole.FOREGROUND }
        val accent = derived.tokens.tokens.first { it.role == TokenRole.ACCENT }
        assertTrue("强调色值不同于前景", accent.argb != fg.argb)
        assertTrue("强调饱和高于前景灰阶", accent.saturation > fg.saturation + Contract.EPS)
        assertTrue("强调对比落在 [1,21]", accent.contrast in 1.0..21.0)
    }

    @Test
    fun `seed channel out of range rejected`() {
        // 通道越界：R=256 与 R=-1 都不存在于 sRGB 空间，显式 Degraded，不出半成品表。
        val high = requireDegraded(derive(seed = Triple(256, 10, 10)))
        assertTrue("理由须说明通道越界", high.reason.contains("通道越界"))
        assertEquals("越界分支令牌表为空", 0, high.tokens.tokens.size)
        val low = requireDegraded(derive(seed = Triple(-1, 0, 0)))
        assertTrue("负通道同样拒绝", low.reason.contains("通道越界"))
    }

    @Test
    fun `empty ladder rejected`() {
        // 阶梯为空：无条目可排，显式 Degraded，不按单枚兜底。
        val degraded = requireDegraded(derive(ladder = emptyList()))
        assertTrue("理由须说明阶梯为空", degraded.reason.contains("阶梯为空"))
        assertEquals("空阶梯令牌表为空", 0, degraded.tokens.tokens.size)
    }

    @Test
    fun `threshold out of range rejected`() {
        // 阈值越界：0.5 等于无对比、25.0 超出 WCAG 极值 21:1，均显式 Degraded，不夹取端点。
        val below = requireDegraded(derive(minContrast = 0.5))
        assertTrue("理由须说明阈值越界", below.reason.contains("对比度下限越界"))
        val above = requireDegraded(derive(minContrast = 25.0))
        assertTrue("超 21 同样拒绝", above.reason.contains("对比度下限越界"))
    }

    @Test
    fun `max steps non positive rejected`() {
        // 步进上限 0 / 负值：没有可行步长，显式 Degraded，不按 1 兜底。
        val zero = requireDegraded(derive(maxSteps = 0))
        assertTrue("理由须说明步进上限非正", zero.reason.contains("步进上限"))
        val negative = requireDegraded(derive(maxSteps = -4))
        assertTrue("负步数同样拒绝", negative.reason.contains("步进上限"))
    }

    @Test
    fun `same input repeated derivation is deterministic`() {
        // 确定性：同输入两次派生，令牌 ARGB 序列与修正记录逐项相等，无时钟 / 随机源。
        val first = requireDerived(derive(seed = paleSeed, minContrast = 4.5))
        val second = requireDerived(derive(seed = paleSeed, minContrast = 4.5))
        assertEquals("两次令牌 ARGB 序列相等",
            first.tokens.tokens.map { it.argb }, second.tokens.tokens.map { it.argb })
        assertEquals("两次修正记录相等", first.fixes, second.fixes)
    }

    @Test
    fun `same seed reproduces identical token table`() {
        // 同种子可复现：两次门面调用逐枚比对通道与对比，结果逐项相等。
        val first = ThemeTokenDeriver.derive(inkSeed, whiteBg, TokenMode.LIGHT, defaultLadder, 1.0)
        val second = ThemeTokenDeriver.derive(inkSeed, whiteBg, TokenMode.LIGHT, defaultLadder, 1.0)
        val f = requireDerived(first)
        val s = requireDerived(second)
        assertEquals("令牌数一致", f.tokens.tokens.size, s.tokens.tokens.size)
        f.tokens.tokens.zip(s.tokens.tokens).forEach { (a, b) ->
            assertEquals("通道逐项相等", a.rgb, b.rgb)
            assertEquals("对比逐项相等", a.contrast, b.contrast, Contract.EPS)
            assertEquals("明度逐项相等", a.lightness, b.lightness, Contract.EPS)
        }
    }

    @Test
    fun `missing background lands insufficient data`() {
        // 背景未给：对比度无参照系，落 InsufficientData，不猜默认底色。
        val insufficient = requireInsufficient(derive(bg = null))
        assertTrue("理由须说明背景色未给", insufficient.reason.contains("背景色未给"))
    }

    @Test
    fun `non finite threshold lands insufficient data`() {
        // 阈值非有限：NaN / ±Infinity 沿对比链污染整表，落 InsufficientData。
        val nan = requireInsufficient(derive(minContrast = Double.NaN))
        assertTrue("理由须说明非有限值", nan.reason.contains("非有限值"))
        val inf = requireInsufficient(derive(minContrast = Double.POSITIVE_INFINITY))
        assertTrue("无穷大同样数据不足", inf.reason.contains("非有限值"))
    }

    @Test
    fun `unknown mode lands insufficient data`() {
        // 模式未知：不猜亮色 / 暗色，落 InsufficientData。
        val insufficient = requireInsufficient(derive(mode = null))
        assertTrue("理由须说明套别未知", insufficient.reason.contains("套别未知"))
    }

    @Test
    fun `ladder position out of range rejected`() {
        // 阶梯位置越界：t=1.2 与 t=-0.3 都无法构成 [0,1] 单向序列，显式 Degraded。
        val high = requireDegraded(derive(ladder = listOf(0.0, 1.2)))
        assertTrue("理由须说明位置越界", high.reason.contains("位置越界"))
        val low = requireDegraded(derive(ladder = listOf(-0.3, 0.5)))
        assertTrue("负位置同样拒绝", low.reason.contains("位置越界"))
    }
}
