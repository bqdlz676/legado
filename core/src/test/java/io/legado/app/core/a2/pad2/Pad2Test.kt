package io.legado.app.core.a2.pad2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * pad2 三件（Padder2 / Model / PadStats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：左 / 中 / 右补白；宽字符按双宽计；填充令牌允许多码点；
 * 源串宽于目标不填充记 CLAMPED；负目标宽 / 空令牌 / 零宽令牌判 INVALID；统计分项对账。
 */
class Pad2Test {

    // ---- 正例 ----

    /** 正常：左对齐，补白落右侧三格。 */
    @Test
    fun leftPadSpacesRight() {
        val r = Padder2.pad("abc", targetWidth = 6, align = PadAlign2.LEFT)
        assertEquals("abc   ", r.padded)
        assertEquals(0, r.leftPad)
        assertEquals(3, r.rightPad)
        assertEquals(PadMark2.PLAIN, r.mark)
    }

    /** 正常：右对齐，补白落左侧三格。 */
    @Test
    fun rightPadSpacesLeft() {
        val r = Padder2.pad("abc", targetWidth = 6, align = PadAlign2.RIGHT)
        assertEquals("   abc", r.padded)
        assertEquals(3, r.leftPad)
        assertEquals(0, r.rightPad)
    }

    /** 正常：居中偶数余量双侧各两格。 */
    @Test
    fun centerEvenSplit() {
        val r = Padder2.pad("abc", targetWidth = 7, align = PadAlign2.CENTER)
        assertEquals("  abc  ", r.padded)
        assertEquals(2, r.leftPad)
        assertEquals(2, r.rightPad)
    }

    /** 正常：居中奇数余量归右侧，左一格右两格。 */
    @Test
    fun centerOddExtraGoesRight() {
        val r = Padder2.pad("abc", targetWidth = 6, align = PadAlign2.CENTER)
        assertEquals(" abc  ", r.padded)
        assertEquals(1, r.leftPad)
        assertEquals(2, r.rightPad)
    }

    /** 正常：CJK 源串按双宽计，「唐诗」宽 4，补两格到 6。 */
    @Test
    fun cjkDoubleWidthSource() {
        val r = Padder2.pad("唐诗", targetWidth = 6, align = PadAlign2.LEFT)
        assertEquals("唐诗  ", r.padded)
        assertEquals(4, r.sourceWidth)
        assertEquals(2, r.rightPad)
    }

    // ---- 边界 ----

    /** 边界：源串已宽于目标宽，原样返回不填充，记 CLAMPED。 */
    @Test
    fun sourceAlreadyWiderClamped() {
        val r = Padder2.pad("abcd", targetWidth = 3)
        assertEquals("abcd", r.padded)
        assertEquals(0, r.leftPad)
        assertEquals(0, r.rightPad)
        assertEquals(PadMark2.CLAMPED, r.mark)
    }

    /** 边界：源宽恰等于目标宽，原样返回不补白。 */
    @Test
    fun targetEqualsSourcePlain() {
        val r = Padder2.pad("abc", targetWidth = 3)
        assertEquals("abc", r.padded)
        assertEquals(0, r.leftPad)
        assertEquals(0, r.rightPad)
        assertEquals(PadMark2.PLAIN, r.mark)
    }

    /** 边界：多码点填充令牌「##」按令牌宽 2 重复两次覆盖缺口。 */
    @Test
    fun multiCodepointFillTokenRepeats() {
        val r = Padder2.pad("a", targetWidth = 5, align = PadAlign2.RIGHT, fill = "##")
        assertEquals("####a", r.padded)
        assertEquals(2, r.leftPad)
        assertEquals(0, r.rightPad)
        assertEquals(PadMark2.PLAIN, r.mark)
    }

    /** 边界：宽体填充令牌「★」记双宽，重复两次覆盖四格缺口。 */
    @Test
    fun wideFillEmojiCounted() {
        val r = Padder2.pad("a", targetWidth = 5, align = PadAlign2.RIGHT, fill = "★")
        assertEquals("★★a", r.padded)
        assertEquals(2, r.leftPad)
    }

    /** 边界：居中 + CJK 源串，双侧各补两格。 */
    @Test
    fun centerWithCjkSource() {
        val r = Padder2.pad("唐诗", targetWidth = 8, align = PadAlign2.CENTER)
        assertEquals(" 唐诗  ", r.padded)
        assertEquals(2, r.leftPad)
        assertEquals(2, r.rightPad)
    }

    // ---- 非法 ----

    /** 非法：目标宽为负判 INVALID，串原样返回。 */
    @Test
    fun negativeTargetWidthInvalid() {
        val r = Padder2.pad("abc", targetWidth = -1)
        assertEquals("abc", r.padded)
        assertEquals(PadMark2.INVALID, r.mark)
    }

    /** 非法：填充令牌为空串判 INVALID。 */
    @Test
    fun emptyFillInvalid() {
        val r = Padder2.pad("abc", targetWidth = 5, fill = "")
        assertEquals(PadMark2.INVALID, r.mark)
        assertTrue(r.leftPad == 0 && r.rightPad == 0)
    }

    /** 非法：零宽组合附加符做令牌无法补白，判 INVALID。 */
    @Test
    fun zeroWidthFillInvalid() {
        val r = Padder2.pad("abc", targetWidth = 5, fill = "\u0300")
        assertEquals(PadMark2.INVALID, r.mark)
    }

    /** 边界：空串作为源，补齐到目标宽，补白落右侧。 */
    @Test
    fun emptyTextPaddedToTarget() {
        val r = Padder2.pad("", targetWidth = 4, align = PadAlign2.LEFT)
        assertEquals("    ", r.padded)
        assertEquals(4, r.rightPad)
        assertEquals(PadMark2.PLAIN, r.mark)
    }

    /** 非法 + 对账：普通补白 / 宽于目标 / 负宽三条混录，快照分项落账。 */
    @Test
    fun statsRecorderAccumulates() {
        val recorder = PadStats2Recorder()
        recorder.record(Padder2.pad("abc", targetWidth = 6, align = PadAlign2.LEFT))
        recorder.record(Padder2.pad("abcd", targetWidth = 3))
        recorder.record(Padder2.pad("abc", targetWidth = -1))
        val s = recorder.snapshot()
        assertEquals(3, s.rounds)
        assertEquals(2, s.paddedCount)
        assertEquals(1, s.clampedCount)
        assertEquals(1, s.invalidCount)
        assertEquals(0, s.assumedCount)
        assertEquals(0, s.overshootCount)
        assertEquals(3, s.leftAligned)
    }
}
