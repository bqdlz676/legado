package io.legado.app.ui.highlight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WB128 · 高亮对比度校验 / 逐档降档状态机单测（纯 JVM，零平台依赖）。
 *
 * 覆盖：黑白极值 21:1、白底浅色不达标、降一档达标、降三档达标、到底档不可达并回报最大可达
 * 比值、前景底色相同拒绝、通道越界拒绝、空色档表拒绝、未知档键拒绝、幂等重放、阈值锚定
 * 4.5、灰底黑字达标 / 白字不达标、降档留痕原档与生效档、对比度单调性抽查、大样本抽样、
 * 确定序不依赖 hash 遍历序、事件分发、阈值边界两侧、同档黑白方向互逆；断言落到具体比值、
 * 档键、档数、拒绝原因与清单次序。
 *
 * 夹具比值口径：Python 参考实现按 WCAG 2.1 相对亮度公式预演锁定（W23 参考实现预验，
 * 不作编译 / 单测通过证据）；断言容差 0.01，尾差不放宽判定。
 */
class HighlightContrastCheckerTest {

    private val black = HighlightColor(255, 0, 0, 0)
    private val white = HighlightColor(255, 255, 255, 255)

    private fun tier(key: String, hex: Long) = ContrastTier(key, hex.toInt())

    /** 纸白浅底 #F7F1E6：白字对比约 1.12，黑字约 18.68。 */
    private val pageTier = tier("t-page", 0xFFF7F1E6L)

    /** 表面浅底 #EFE8D8：白字约 1.22，黑字约 17.20。 */
    private val surfaceTier = tier("t-surface", 0xFFEFE8D8L)

    /** 灰褐 #9B9687：白字约 2.96，黑字约 7.11。 */
    private val tertiaryTier = tier("t-tertiary", 0xFF9B9687L)

    /** 古铜 #8B6914：白字约 5.09 达标，黑字约 4.13 不达标。 */
    private val copperTier = tier("t-copper", 0xFF8B6914L)

    /** 茶褐 #5C4F3A：白字约 7.97，黑字约 2.63。 */
    private val secondaryTier = tier("t-secondary", 0xFF5C4F3AL)

    private val twoTier = listOf(pageTier, copperTier)
    private val fourTier = listOf(pageTier, surfaceTier, tertiaryTier, copperTier)
    private val allFailTier = listOf(pageTier, surfaceTier, tertiaryTier)

    // ---------- 主路径：达标与极值 ----------

    @Test
    fun `black on white reaches satisfied with extreme 21 to 1 ratio`() {
        val table = listOf(tier("t-white", 0xFFFFFFFFL))

        val state = HighlightContrastChecker.evaluate(black, "t-white", table)

        assertTrue(state is HighlightContrastState.Satisfied)
        val satisfied = state as HighlightContrastState.Satisfied
        assertEquals("t-white", satisfied.tierKey)
        assertEquals(21.0, satisfied.contrastRatio, 0.01)
    }

    @Test
    fun `white on light page background is below threshold and unreachable`() {
        val state = HighlightContrastChecker.evaluate(white, "t-page", listOf(pageTier))

        assertTrue(state is HighlightContrastState.Unreachable)
        val unreachable = state as HighlightContrastState.Unreachable
        assertEquals("t-page", unreachable.originalTierKey)
        assertTrue(unreachable.maxReachableRatio < HighlightContrastLimits.CONTRAST_THRESHOLD)
        assertEquals(1.12, unreachable.maxReachableRatio, 0.01)
    }

    @Test
    fun `single downgrade step reaches satisfied on copper tier`() {
        val state = HighlightContrastChecker.evaluate(white, "t-page", twoTier)

        assertTrue(state is HighlightContrastState.Downgraded)
        val downgraded = state as HighlightContrastState.Downgraded
        assertEquals("t-page", downgraded.originalTierKey)
        assertEquals("t-copper", downgraded.effectiveTierKey)
        assertEquals(1, downgraded.downgradeSteps)
        assertEquals(5.09, downgraded.contrastRatio, 0.01)
    }

    @Test
    fun `three downgrade steps reach satisfied on last passing tier`() {
        val state = HighlightContrastChecker.evaluate(white, "t-page", fourTier)

        assertTrue(state is HighlightContrastState.Downgraded)
        val downgraded = state as HighlightContrastState.Downgraded
        assertEquals("t-page", downgraded.originalTierKey)
        assertEquals("t-copper", downgraded.effectiveTierKey)
        assertEquals(3, downgraded.downgradeSteps)
        assertEquals(5.09, downgraded.contrastRatio, 0.01)
    }

    // ---------- 不可达 ----------

    @Test
    fun `bottom tier still failing reaches unreachable with max reachable ratio`() {
        val state = HighlightContrastChecker.evaluate(white, "t-page", allFailTier)

        assertTrue(state is HighlightContrastState.Unreachable)
        val unreachable = state as HighlightContrastState.Unreachable
        assertEquals("t-tertiary", unreachable.bestTierKey)
        assertEquals(2.96, unreachable.maxReachableRatio, 0.01)
        assertEquals(listOf("t-page", "t-surface", "t-tertiary"), unreachable.triedTierKeys)
    }

    @Test
    fun `unreachable max reachable ratio equals best tried tier`() {
        val state = HighlightContrastChecker.evaluate(white, "t-page", allFailTier)
        val unreachable = state as HighlightContrastState.Unreachable

        val expected = listOf(pageTier, surfaceTier, tertiaryTier).maxOf {
            HighlightContrastChecker.evaluate(white, it.key, listOf(it))
                .let { s -> (s as HighlightContrastState.Unreachable).maxReachableRatio }
        }
        assertEquals(expected, unreachable.maxReachableRatio, 0.001)
    }

    // ---------- 拒绝边界 ----------

    @Test
    fun `identical foreground and background are rejected as same color`() {
        val table = listOf(tier("t-white", 0xFFFFFFFFL))

        val state = HighlightContrastChecker.evaluate(white, "t-white", table)

        assertTrue(state is HighlightContrastState.Rejected)
        val rejected = state as HighlightContrastState.Rejected
        assertEquals(ContrastRejectReason.SAME_COLOR, rejected.reason)
    }

    @Test
    fun `channel out of upper bound is rejected`() {
        val badColor = HighlightColor(256, 0, 0, 0)

        val state = HighlightContrastChecker.evaluate(badColor, "t-page", twoTier)

        assertTrue(state is HighlightContrastState.Rejected)
        assertEquals(
            ContrastRejectReason.COLOR_OUT_OF_RANGE,
            (state as HighlightContrastState.Rejected).reason,
        )
    }

    @Test
    fun `negative channel is rejected`() {
        val badColor = HighlightColor(255, -1, 12, 30)

        val state = HighlightContrastChecker.evaluate(badColor, "t-page", twoTier)

        assertTrue(state is HighlightContrastState.Rejected)
        assertEquals(
            ContrastRejectReason.COLOR_OUT_OF_RANGE,
            (state as HighlightContrastState.Rejected).reason,
        )
    }

    @Test
    fun `empty tier table is rejected`() {
        val state = HighlightContrastChecker.evaluate(black, "t-page", emptyList())

        assertTrue(state is HighlightContrastState.Rejected)
        assertEquals(
            ContrastRejectReason.EMPTY_TIER_TABLE,
            (state as HighlightContrastState.Rejected).reason,
        )
    }

    @Test
    fun `unknown requested tier key is rejected without falling back`() {
        val state = HighlightContrastChecker.evaluate(white, "t-missing", twoTier)

        assertTrue(state is HighlightContrastState.Rejected)
        assertEquals(
            ContrastRejectReason.TIER_KEY_NOT_FOUND,
            (state as HighlightContrastState.Rejected).reason,
        )
    }

    // ---------- 阈值与灰底方向 ----------

    @Test
    fun `threshold constant anchors WCAG AA body text 4 point 5`() {
        assertEquals(4.5, HighlightContrastLimits.CONTRAST_THRESHOLD, 0.0)
        assertTrue(HighlightContrastLimits.RATIO_EPSILON in 0.0..1.0)
    }

    @Test
    fun `black on mid gray passes contrast threshold`() {
        val gray = tier("t-gray", 0xFF808080L)

        val state = HighlightContrastChecker.evaluate(black, "t-gray", listOf(gray))

        assertTrue(state is HighlightContrastState.Satisfied)
        assertEquals(5.32, (state as HighlightContrastState.Satisfied).contrastRatio, 0.01)
    }

    @Test
    fun `white on mid gray fails contrast threshold`() {
        val gray = tier("t-gray", 0xFF808080L)

        val state = HighlightContrastChecker.evaluate(white, "t-gray", listOf(gray))

        assertTrue(state is HighlightContrastState.Unreachable)
        assertEquals(3.95, (state as HighlightContrastState.Unreachable).maxReachableRatio, 0.01)
    }

    @Test
    fun `near boundary gray passes with black and fails with white`() {
        val gray76 = tier("t-gray76", 0xFF767676L)
        val gray77 = tier("t-gray77", 0xFF777777L)

        val blackSide = HighlightContrastChecker.evaluate(black, "t-gray76", listOf(gray76))
        val whiteSide = HighlightContrastChecker.evaluate(white, "t-gray77", listOf(gray77))

        assertTrue(blackSide is HighlightContrastState.Satisfied)
        assertEquals(4.62, (blackSide as HighlightContrastState.Satisfied).contrastRatio, 0.01)
        assertTrue(whiteSide is HighlightContrastState.Unreachable)
        assertEquals(4.48, (whiteSide as HighlightContrastState.Unreachable).maxReachableRatio, 0.01)
    }

    @Test
    fun `tertiary tier keeps black text and drops white text`() {
        val blackSide = HighlightContrastChecker.evaluate(black, "t-tertiary", listOf(tertiaryTier))
        val whiteSide = HighlightContrastChecker.evaluate(white, "t-tertiary", listOf(tertiaryTier))

        assertTrue(blackSide is HighlightContrastState.Satisfied)
        assertEquals(7.11, (blackSide as HighlightContrastState.Satisfied).contrastRatio, 0.01)
        assertTrue(whiteSide is HighlightContrastState.Unreachable)
        assertEquals(2.96, (whiteSide as HighlightContrastState.Unreachable).maxReachableRatio, 0.01)
    }

    // ---------- 降档留痕与单调性 ----------

    @Test
    fun `downgraded state carries original tier effective tier and step count`() {
        val state = HighlightContrastChecker.evaluate(white, "t-page", fourTier)

        val downgraded = state as HighlightContrastState.Downgraded
        assertEquals("t-page", downgraded.originalTierKey)
        assertEquals("t-copper", downgraded.effectiveTierKey)
        assertTrue(downgraded.downgradeSteps >= 1)
        assertTrue(downgraded.contrastRatio >= HighlightContrastLimits.CONTRAST_THRESHOLD)
    }

    @Test
    fun `black text contrast decreases monotonically as background darkens`() {
        val ordered = listOf(pageTier, surfaceTier, tertiaryTier, copperTier, secondaryTier)
        val ratios = ordered.map { tier ->
            when (val s = HighlightContrastChecker.evaluate(black, tier.key, listOf(tier))) {
                is HighlightContrastState.Satisfied -> s.contrastRatio
                is HighlightContrastState.Unreachable -> s.maxReachableRatio
                else -> error("不应进入拒绝态：$s")
            }
        }
        for (i in 0 until ratios.size - 1) {
            assertTrue("比值应随底色加深非递增：$ratios", ratios[i] >= ratios[i + 1] - 1e-9)
        }
    }

    // ---------- 幂等 / 确定序 / 事件 ----------

    @Test
    fun `repeat evaluation on same input is idempotent field by field`() {
        val first = HighlightContrastChecker.evaluate(white, "t-page", fourTier)
        val second = HighlightContrastChecker.evaluate(white, "t-page", fourTier)

        assertEquals(first, second)
    }

    @Test
    fun `large sample of deterministic colors yields stable repeated results`() {
        val sample = (0 until 60).map { i ->
            HighlightColor(
                alpha = 255,
                red = (i * 37) % 256,
                green = (i * 91) % 256,
                blue = (i * 53) % 256,
            )
        }

        for (color in sample) {
            val first = HighlightContrastChecker.evaluate(color, "t-page", fourTier)
            val second = HighlightContrastChecker.evaluate(color, "t-page", fourTier)
            assertEquals(first, second)
        }
    }

    @Test
    fun `result follows listed tier order and does not depend on hash iteration`() {
        val builtInline = listOf(pageTier, surfaceTier, tertiaryTier, copperTier)
        val rebuilt = linkedSetOf(pageTier, surfaceTier, tertiaryTier, copperTier).toList()

        val first = HighlightContrastChecker.evaluate(white, "t-page", builtInline)
        val second = HighlightContrastChecker.evaluate(white, "t-page", rebuilt)

        assertEquals(first, second)
        val downgraded = first as HighlightContrastState.Downgraded
        assertEquals("t-copper", downgraded.effectiveTierKey)
    }

    @Test
    fun `check event dispatches to same result as direct evaluate`() {
        val event = HighlightContrastEvent.Check(white, "t-page", fourTier)
        val direct = HighlightContrastChecker.evaluate(white, "t-page", fourTier)

        val viaEvent = HighlightContrastChecker.reduce(
            HighlightContrastState.Rejected(ContrastRejectReason.SAME_COLOR, "占位上一态"),
            event,
        )

        assertEquals(direct, viaEvent)
    }
}
