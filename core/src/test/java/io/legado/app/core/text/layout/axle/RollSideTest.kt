package io.legado.app.core.text.layout.axle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 卷边侧带裁决单测：无卷边留常规侧、过近留痕、左右互换。纯 JVM 夹具。
 */
class RollSideTest {

    private val rightSpec = AxleSpec.of(
        headPx = 40f, tailPx = 30f, rollPx = 20f,
        headGapPx = 10f, rollGapPx = 10f, side = AxleSide.RIGHT, pageHeightPx = 300f,
    )

    // ⑦ side=NONE：所有带保持常规侧，标 noRoll，不做互换。
    @Test
    fun `none roll keeps bands on regular side marked noRoll`() {
        val noneSpec = AxleSpec.of(
            headPx = 40f, tailPx = 30f, rollPx = 0f,
            headGapPx = 10f, rollGapPx = 10f, side = AxleSide.NONE, pageHeightPx = 300f,
        )
        val rightBand = SideBand(BandKind.PAGE_NUMBER, AxleSide.RIGHT, 12f)
        val leftBand = SideBand(BandKind.ANNOTATION, AxleSide.LEFT, 12f)
        val rolled = RolledBand.rollSide(noneSpec, listOf(rightBand, leftBand))

        assertEquals(2, rolled.size)
        assertTrue(rolled.all { it.noRoll })
        assertFalse(rolled.any { it.flipped })
        assertFalse(rolled.any { it.tooClose })
        assertEquals(AxleSide.RIGHT, rolled[0].placedSide)
        assertEquals(AxleSide.LEFT, rolled[1].placedSide)
    }

    // ⑧ 贴卷边且距边 ≤ rollGap 标 tooClose（再窄就被卷进去）；距边留白足够不标。
    @Test
    fun `band near roll edge within gap is marked tooClose`() {
        val close = RolledBand.rollSide(
            rightSpec, SideBand(BandKind.PAGE_NUMBER, AxleSide.RIGHT, 4f),
        )
        assertTrue(close.tooClose)

        val safe = RolledBand.rollSide(
            rightSpec, SideBand(BandKind.PAGE_NUMBER, AxleSide.RIGHT, 12f),
        )
        assertFalse(safe.tooClose)
    }

    // ⑨ 靠卷边的带左右互换到对面；另一侧的带不动。
    @Test
    fun `band on roll side flips to the opposite side`() {
        val onRoll = RolledBand.rollSide(
            rightSpec, SideBand(BandKind.LABEL, AxleSide.RIGHT, 12f),
        )
        assertTrue(onRoll.flipped)
        assertEquals(AxleSide.LEFT, onRoll.placedSide)

        val offRoll = RolledBand.rollSide(
            rightSpec, SideBand(BandKind.ANNOTATION, AxleSide.LEFT, 12f),
        )
        assertFalse(offRoll.flipped)
        assertEquals(AxleSide.LEFT, offRoll.placedSide)

        // 左侧卷起时，靠左的带翻到右侧。
        val leftSpec = AxleSpec.of(
            headPx = 40f, tailPx = 30f, rollPx = 20f,
            headGapPx = 10f, rollGapPx = 10f, side = AxleSide.LEFT, pageHeightPx = 300f,
        )
        val leftBand = RolledBand.rollSide(
            leftSpec, SideBand(BandKind.PAGE_NUMBER, AxleSide.LEFT, 12f),
        )
        assertTrue(leftBand.flipped)
        assertEquals(AxleSide.RIGHT, leftBand.placedSide)
    }
}
