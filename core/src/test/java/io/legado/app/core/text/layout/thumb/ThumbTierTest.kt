package io.legado.app.core.text.layout.thumb

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 缩略档位单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单④档位按短边划分正确；⑤阈值逆序判 invalid 回落默认。
 */
class ThumbTierTest {

    // —— ④ 档位按短边划分正确（默认 24 / 96） ——

    @Test
    fun `默认阈值按短边切 STRIPE BLOCK DETAIL`() {
        assertEquals(ThumbTier.STRIPE, ThumbTierPlanner.tierOf(12).tier)
        assertEquals(ThumbTier.STRIPE, ThumbTierPlanner.tierOf(23).tier)
        // 24 起进色块档。
        assertEquals(ThumbTier.BLOCK, ThumbTierPlanner.tierOf(24).tier)
        assertEquals(ThumbTier.BLOCK, ThumbTierPlanner.tierOf(60).tier)
        assertEquals(ThumbTier.BLOCK, ThumbTierPlanner.tierOf(95).tier)
        // 96 起进真缩略档。
        assertEquals(ThumbTier.DETAIL, ThumbTierPlanner.tierOf(96).tier)
        assertEquals(ThumbTier.DETAIL, ThumbTierPlanner.tierOf(200).tier)
    }

    @Test
    fun `可注入阈值覆盖默认分界`() {
        val tight = TierThresholds(stripeBelow = 16, blockBelow = 64)
        assertEquals(ThumbTier.STRIPE, ThumbTierPlanner.tierOf(10, tight).tier)
        assertEquals(ThumbTier.BLOCK, ThumbTierPlanner.tierOf(32, tight).tier)
        assertEquals(ThumbTier.DETAIL, ThumbTierPlanner.tierOf(100, tight).tier)
    }

    // —— ⑤ 阈值逆序判 invalid 回落默认 ——

    @Test
    fun `阈值逆序判 invalid 并按默认阈值切档`() {
        // 96 不小于 24：逆序非法；px=60 按默认口径应落 BLOCK。
        val reversed = TierThresholds(stripeBelow = 96, blockBelow = 24)
        val result = ThumbTierPlanner.tierOf(60, reversed)
        assertTrue(result.invalid)
        assertEquals(ThumbTier.BLOCK, result.tier)
    }

    @Test
    fun `阈值相等或负值同样非法回落默认`() {
        val equal = TierThresholds(stripeBelow = 48, blockBelow = 48)
        assertTrue(equal.invalid)
        assertTrue(ThumbTierPlanner.tierOf(100, equal).invalid)

        val neg = TierThresholds(stripeBelow = -1, blockBelow = 96)
        assertTrue(neg.invalid)
        assertEquals(ThumbTier.DETAIL, ThumbTierPlanner.tierOf(100, neg).tier)
    }
}
