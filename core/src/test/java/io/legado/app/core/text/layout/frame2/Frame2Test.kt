package io.legado.app.core.text.layout.frame2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 版框四面线型内核单测：单面归一、体例组合、四角对齐、墨阶折算、统计对账。
 * 纯 JVM 夹具，只用 org.junit；不读资产、不联网、不依赖兄弟包。
 *
 * 断言回源生产件口径：每条用例标注「改坏哪条规则会让它红」。本文件不改生产件，不跑本地编译。
 */
class Frame2Test {

    private fun border(
        side: String?,
        thickness: Double = 1.0,
        inset: Double = 0.0,
        double: Boolean = false,
        gap: Double? = null,
    ) = Border(side, thickness, inset, double, gap)

    /** ① 未知 side 判 invalid 标 assumed，组合层剔除该面、不留 UNKNOWN 面。 */
    @Test
    fun `unknown side is invalid assumed and dropped in compose`() {
        val dirty = border("NORTH")
        assertTrue(dirty.invalid)
        assertTrue(dirty.assumed)

        val frame = Compose.compose(listOf(dirty), "SINGLE")
        assertEquals(4, frame.borders.size)
        assertFalse(frame.borders.any { it.side == BorderSide.UNKNOWN })
    }

    /** ② thicknessPx ≤0 回落 1px 标 assumed：脏线宽不进编排。 */
    @Test
    fun `non positive thickness falls back to one pixel and marked assumed`() {
        val b = border("TOP", thickness = -2.0)
        assertTrue(b.assumed)
        assertTrue(b.invalid)
        assertEquals(1.0, b.effectiveThicknessPx, 1e-9)
    }

    /** ③ insetPx <0 钳到 0 标 clamped：负内缩不把线画进版心。 */
    @Test
    fun `negative inset is clamped to zero and marked clamped`() {
        val b = border("TOP", inset = -4.0)
        assertTrue(b.clamped)
        assertEquals(0.0, b.effectiveInsetPx, 1e-9)
    }

    /** ④ 双线间距过近标 tooClose，压到两倍线宽；达标间距原样保留。 */
    @Test
    fun `double line gap too close is raised to twice thickness`() {
        val close = border("TOP", thickness = 2.0, double = true, gap = 1.0)
        assertTrue(close.tooClose)
        assertEquals(4.0, close.effectiveGapPx, 1e-9)

        val ok = border("TOP", thickness = 2.0, double = true, gap = 5.0)
        assertFalse(ok.tooClose)
        assertEquals(5.0, ok.effectiveGapPx, 1e-9)
    }

    /** ⑤ 四体例面数正确：QUADRUPLE / DOUBLE_LEFT_RIGHT / SINGLE 各四面，NONE 空面；双线归属对齐体例。 */
    @Test
    fun `four styles carry correct face counts and double membership`() {
        val empty = emptyList<Border>()

        val quadruple = Compose.compose(empty, "QUADRUPLE")
        assertEquals(4, quadruple.borders.size)
        assertTrue(quadruple.borders.all { it.doubleLine })

        val doubleLeftRight = Compose.compose(empty, "DOUBLE_LEFT_RIGHT")
        assertEquals(4, doubleLeftRight.borders.size)
        val doubleSides = doubleLeftRight.borders.filter { it.doubleLine }.map { it.side }.toSet()
        assertEquals(setOf(BorderSide.LEFT, BorderSide.RIGHT), doubleSides)

        val single = Compose.compose(empty, "SINGLE")
        assertEquals(4, single.borders.size)
        assertTrue(single.borders.none { it.doubleLine })

        val none = Compose.compose(empty, "NONE")
        assertEquals(0, none.borders.size)
    }

    /** ⑥ 缺面补默认面标 filled：输入面几何沿用，缺面取默认线宽与内缩。 */
    @Test
    fun `missing side is filled with default and marked filled`() {
        val frame = Compose.compose(listOf(border("TOP", thickness = 2.0, inset = 1.0)), "SINGLE")
        assertTrue(frame.filled)

        val top = frame.borders.first { it.side == BorderSide.TOP }
        assertEquals(2.0, top.thicknessPx, 1e-9)
        assertEquals(1.0, top.insetPx, 1e-9)

        val left = frame.borders.first { it.side == BorderSide.LEFT }
        assertEquals(Border.DEFAULT_THICKNESS_PX, left.thicknessPx, 1e-9)
        assertEquals(Border.DEFAULT_INSET_PX, left.insetPx, 1e-9)
    }

    /** ⑦ NONE 体例产空框标 bare：即便输入有面也不出线。 */
    @Test
    fun `none style yields bare empty frame`() {
        val frame = Compose.compose(listOf(border("TOP")), "NONE")
        assertTrue(frame.bare)
        assertTrue(frame.borders.isEmpty())
    }

    /** ⑧ 未知体例回落 SINGLE 标 assumed：脏体例不出缺边框。 */
    @Test
    fun `unknown style falls back to single and marked assumed`() {
        val frame = Compose.compose(emptyList(), "FRAME_X")
        assertTrue(frame.assumed)
        assertEquals(FrameStyle.SINGLE, frame.style)
        assertEquals(4, frame.borders.size)
    }

    /** ⑨ 四角：线宽取大者标 mismatch，内索取小者标 insetDiff，两面皆无标 noCorner。 */
    @Test
    fun `corners take max thickness min inset and mark missing corner`() {
        val top = border("TOP", thickness = 3.0, inset = 2.0)
        val left = border("LEFT", thickness = 1.0, inset = 5.0)
        val corners = Corner.corner(listOf(top, left))

        val topLeft = requireNotNull(corners[CornerKind.TOP_LEFT]) { "左上角应在场" }
        assertTrue(topLeft.mismatch)
        assertEquals(3.0, topLeft.thicknessPx, 1e-9)
        assertTrue(topLeft.insetDiff)
        assertEquals(2.0, topLeft.insetPx, 1e-9)

        // 仅单面到场的角不算无角；两面皆无（BR）才标 noCorner。
        val topRight = requireNotNull(corners[CornerKind.TOP_RIGHT]) { "右上角应在场" }
        val bottomLeft = requireNotNull(corners[CornerKind.BOTTOM_LEFT]) { "左下角应在场" }
        val bottomRight = requireNotNull(corners[CornerKind.BOTTOM_RIGHT]) { "右下角应在场" }
        assertFalse(topRight.noCorner)
        assertFalse(bottomLeft.noCorner)
        assertTrue(bottomRight.noCorner)
    }

    /** ⑩ 墨阶折算：乘线宽、低于 0.5px 托底 1px 标 invisible、超上限标 dominant；level ≤0 归 0.5；空面返空 invalid。 */
    @Test
    fun `ink scales width floors invisible marks dominant and falls back`() {
        val faint = Ink.ink(listOf(border("TOP", thickness = 1.0)), 0.2)
        assertFalse(faint.invalid)
        assertEquals(1, faint.invisibleCount)
        assertTrue(faint.borders[0].invisible)
        assertEquals(1.0, faint.borders[0].thicknessPx, 1e-9)

        val normal = Ink.ink(listOf(border("TOP", thickness = 2.0)), 0.5)
        assertEquals(1.0, normal.borders[0].thicknessPx, 1e-9)
        assertFalse(normal.borders[0].invisible)

        val dominant = Ink.ink(listOf(border("TOP", thickness = 2.0)), 0.95)
        assertTrue(dominant.dominant)
        assertEquals(1, dominant.dominantCount)

        val badLevel = Ink.ink(listOf(border("TOP", thickness = 2.0)), 0.0)
        assertTrue(badLevel.invalid)
        assertEquals(1.0, badLevel.borders[0].thicknessPx, 1e-9)

        val empty = Ink.ink(emptyList(), 0.8)
        assertTrue(empty.invalid)
        assertTrue(empty.borders.isEmpty())
    }

    /** ⑪ 统计与输入一致：体例、留痕、线宽均值 / 最大、双线框逐项对账。 */
    @Test
    fun `stats snapshot matches recorded input`() {
        val raw = listOf(
            border("TOP", thickness = 2.0, inset = 1.0, double = true, gap = 1.0),
            border("LEFT", thickness = 2.0, inset = 1.0, double = true, gap = 5.0),
            border("BOTTOM", thickness = -1.0, inset = -2.0),
            border("SIDE_X"),
        )
        val frame = Compose.compose(raw, "QUADRUPLE")
        val corners = Corner.corner(raw)
        val inked = Ink.ink(raw, 0.95)

        val stats = FrameStats()
        stats.recordFrame(raw, frame, corners, inked)
        val snap = stats.snapshot()

        assertEquals(1, snap.frameCount)
        assertEquals(1, snap.quadrupleCount)
        assertEquals(0, snap.singleCount)
        assertEquals(0, snap.noneCount)
        assertEquals(1, snap.doubleFrameCount)
        assertEquals(1, snap.tooCloseCount)
        assertEquals(1, snap.clampedCount)
        assertEquals(2, snap.assumedCount)
        assertEquals(2, snap.invalidCount)
        assertEquals(1, snap.filledCount)
        assertEquals(0, snap.bareCount)
        assertEquals(0, snap.mismatchCount)
        assertEquals(0, snap.insetDiffCount)
        assertEquals(1, snap.noCornerCount)
        assertEquals(0, snap.invisibleCount)
        assertEquals(2, snap.dominantCount)
        assertTrue(snap.maxLineWidthPx > 0.0)
        assertTrue(snap.avgLineWidthPx > 0.0)
    }
}
