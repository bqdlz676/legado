package io.legado.app.core.text.layout.plate

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 古籍版框 / 界行 / 鱼尾坐标单测（纯 JVM，只用 org.junit + JDK，不引 Android / Compose 类型）。
 *
 * 覆盖口径：①默认比例 3:2 出留白；②比例 ≤0 判 invalid 回落默认；③留白为整数且不超页高；
 * ④线宽 ≤0 钳 1 标 clamped；⑤版框内空塌陷判 collapsed；⑥界行 x 坐标等距；
 * ⑦count <1 钳 1 标 clamped；⑧界行总宽超内空标 crowded；⑨鱼尾落在版心中线与偏移位置；
 * ⑩offsetFromTop 越界钳制标 clamped；⑪统计与输入一致。
 * 断言全部针对真实结论数值，不写恒真断言；不跑编译（禁本地编译，留云端 CI）。
 */
class PlateLayoutTest {

    private val pageH = 600
    private val lineHeightPx = 40

    /** 基础版框：外沿 0,0..300,400，四边线宽 2；内空 2,2..298,398（宽 296 高 396）。 */
    private fun frame() =
        PlateFrame.of(
            leftX = 0.0,
            topY = 0.0,
            rightX = 300.0,
            bottomY = 400.0,
            leftW = 2,
            topW = 2,
            rightW = 2,
            bottomW = 2,
        )

    // —— ① 默认比例 3:2 出留白 ——

    @Test
    fun `default three two ratio splits margins`() {
        val ratio = MarginRatio.of(3.0, 2.0)
        assertFalse(ratio.invalid)
        val margins = ratio.margins(pageH, lineHeightPx)
        // 可用高 560：天头 560×3/5=336，地脚 560×2/5=224，除尽余量 0。
        assertEquals(336, margins.headPx)
        assertEquals(224, margins.footPx)
        assertEquals(0, margins.remainderPx)
    }

    // —— ② 比例 ≤0 判 invalid 回落默认 ——

    @Test
    fun `non positive ratio is invalid and falls back to default`() {
        val negatives = listOf(
            MarginRatio.of(-3.0, 2.0),
            MarginRatio.of(3.0, 0.0),
            MarginRatio.of(0.0, 0.0),
            MarginRatio.of(-1.0, -1.0),
        )
        for (ratio in negatives) {
            assertTrue(ratio.invalid)
            assertEquals(MarginRatio.DEFAULT_HEAD, ratio.headRatio, 1e-9)
            assertEquals(MarginRatio.DEFAULT_FOOT, ratio.footRatio, 1e-9)
        }
    }

    // —— ③ 留白为整数且不超页高 ——

    @Test
    fun `margins are integers within page height and conserve remainder`() {
        val ratio = MarginRatio.of(3.0, 2.0)
        for (h in listOf(600, 601, 40, 37)) {
            val margins = ratio.margins(h, lineHeightPx)
            // 上下留白与余量之和等于可用高，整数守恒；合计不越页高。
            val freeH = (h - lineHeightPx).coerceAtLeast(0)
            assertEquals(freeH, margins.headPx + margins.footPx + margins.remainderPx)
            assertTrue(margins.headPx + margins.footPx <= h)
            assertTrue(margins.remainderPx >= 0)
        }
        // 601：可用 561，天头 floor(336.6)=336，地脚 floor(224.4)=224，余量 1。
        val odd = ratio.margins(601, lineHeightPx)
        assertEquals(336, odd.headPx)
        assertEquals(224, odd.footPx)
        assertEquals(1, odd.remainderPx)
    }

    // —— ④ 线宽 ≤0 钳 1 标 clamped ——

    @Test
    fun `non positive stroke widths clamp to one and flag clamped`() {
        val f = PlateFrame.of(
            leftX = 0.0,
            topY = 0.0,
            rightX = 300.0,
            bottomY = 400.0,
            leftW = 0,
            topW = -1,
            rightW = 2,
            bottomW = 2,
        )
        assertTrue(f.clamped)
        assertEquals(1, f.leftW)
        assertEquals(1, f.topW)
        assertEquals(2, f.rightW)
        assertEquals(2, f.bottomW)
        assertFalse(f.collapsed)
    }

    // —— ⑤ 版框内空塌陷判 collapsed ——

    @Test
    fun `degenerate inner area is collapsed`() {
        // 左右线宽之和吃光外宽：内空右沿落到左沿以左。
        val constrictedWidth = PlateFrame.of(
            leftX = 0.0,
            topY = 0.0,
            rightX = 10.0,
            bottomY = 400.0,
            leftW = 6,
            topW = 2,
            rightW = 6,
            bottomW = 2,
        )
        assertTrue(constrictedWidth.collapsed)
        assertTrue(constrictedWidth.innerWidth <= 0.0)

        // 上下线宽吃光外高：内空下沿落到上沿以以上。
        val constrictedHeight = PlateFrame.of(
            leftX = 0.0,
            topY = 0.0,
            rightX = 300.0,
            bottomY = 10.0,
            leftW = 2,
            topW = 6,
            rightW = 2,
            bottomW = 6,
        )
        assertTrue(constrictedHeight.collapsed)
        assertTrue(constrictedHeight.innerHeight <= 0.0)

        assertFalse(frame().collapsed)
    }

    // —— ⑥ 界行 x 坐标等距 ——

    @Test
    fun `rule x coordinates are equally spaced`() {
        val result = ColumnRule.rules(frame(), count = 3, widthPx = 2)
        assertFalse(result.crowded)
        assertEquals(3, result.rules.size)
        val f = frame()
        assertEquals(f.innerLeft, result.rules.first(), 1e-9)
        val interval = f.innerWidth / 3.0
        for (i in 0 until 2) {
            assertEquals(interval, result.rules[i + 1] - result.rules[i], 1e-9)
        }
    }

    // —— ⑦ count <1 钳 1 标 clamped ——

    @Test
    fun `count below one clamps to one and flag clamped`() {
        val result = ColumnRule.rules(frame(), count = 0, widthPx = 3)
        assertTrue(result.clamped)
        assertEquals(1, result.count)
        assertEquals(1, result.rules.size)
    }

    // —— ⑧ 界行总宽超内空标 crowded ——

    @Test
    fun `rules wider than inner width flagged crowded without trimming`() {
        // 5 条 × 80px = 400 > 内空 296：拥挤如实报告，坐标不裁。
        val crowded = ColumnRule.rules(frame(), count = 5, widthPx = 80)
        assertTrue(crowded.crowded)
        assertEquals(5, crowded.rules.size)

        // 3 条 × 50px = 150 ≤ 296：不挤。
        val loose = ColumnRule.rules(frame(), count = 3, widthPx = 50)
        assertFalse(loose.crowded)
    }

    // —— ⑨ 鱼尾落在版心中线与偏移位置 ——

    @Test
    fun `fish tails sit at midline and requested offset`() {
        val f = frame()
        val result = FishTail.tails(f, offsetFromTop = 100.0, heightPx = 20)
        assertFalse(result.invalid)
        assertFalse(result.clamped)
        // 中线 y = 内空顶 2 + 偏移 100 = 102；横向中线 x = 2 + 296/2 = 150。
        assertEquals(102.0, result.centerY, 1e-9)
        assertEquals(150.0, result.upper.leftX + (result.upper.rightX - result.upper.leftX) / 2.0, 1e-9)
        // 上鱼尾在中线以上，下鱼尾在中线以下，共用中线 y。
        assertEquals(result.centerY, result.upper.bottomY, 1e-9)
        assertEquals(result.centerY, result.lower.topY, 1e-9)
        assertEquals(20.0, result.lower.bottomY - result.centerY, 1e-9)
    }

    // —— ⑩ offsetFromTop 越界钳制标 clamped ——

    @Test
    fun `out of range offset clamps to midline and flag clamped`() {
        val f = frame()
        // 内空高 396：500 探出下沿，−10 探出上沿，都回版心中线 y = 2 + 198 = 200。
        val below = FishTail.tails(f, offsetFromTop = 500.0, heightPx = 20)
        assertTrue(below.clamped)
        assertEquals(200.0, below.centerY, 1e-9)

        val above = FishTail.tails(f, offsetFromTop = -10.0, heightPx = 20)
        assertTrue(above.clamped)
        assertEquals(200.0, above.centerY, 1e-9)

        // 高度 ≤0 判 invalid，回执零矩形。
        val badHeight = FishTail.tails(f, offsetFromTop = 100.0, heightPx = 0)
        assertTrue(badHeight.invalid)
        assertEquals(0.0, badHeight.upper.rightX - badHeight.upper.leftX, 1e-9)
    }

    // —— ⑪ 统计与输入一致 ——

    @Test
    fun `stats snapshot matches recorded inputs`() {
        val stats = PlateStats()

        // invalid ×1：比例非法回落；余量回写 1。
        val badRatio = MarginRatio.of(0.0, 2.0)
        val margins = badRatio.margins(601, lineHeightPx)
        stats.recordMargin(badRatio, margins)

        // collapsed ×1：先录塌陷框，基础框后录——内空宽高取末次，回写 296×396。
        val collapsedFrame = PlateFrame.of(
            leftX = 0.0, topY = 0.0, rightX = 10.0, bottomY = 400.0,
            leftW = 6, topW = 2, rightW = 6, bottomW = 2,
        )
        stats.recordFrame(collapsedFrame)
        stats.recordFrame(frame())

        // crowded ×1：5 条 × 80；随后录 count=0 钳制件（clamped +1，条数末次回写 1）。
        stats.recordRules(ColumnRule.rules(frame(), count = 5, widthPx = 80))
        stats.recordRules(ColumnRule.rules(frame(), count = 0, widthPx = 3))

        // invalid ×1：鱼尾高度 0；clamped ×1：偏移越界。
        stats.recordTails(FishTail.tails(frame(), offsetFromTop = 100.0, heightPx = 0))
        stats.recordTails(FishTail.tails(frame(), offsetFromTop = 500.0, heightPx = 20))

        val snap = stats.snapshot()
        assertEquals(2, snap.invalid)
        assertEquals(2, snap.clamped)
        assertEquals(1, snap.collapsed)
        assertEquals(1, snap.crowded)
        assertEquals(296.0, snap.innerWidth, 1e-9)
        assertEquals(396.0, snap.innerHeight, 1e-9)
        assertEquals(1, snap.columnCount)
        assertEquals(1, snap.remainderPx)

        assertEquals(PlateStats.Empty, PlateStats().snapshot())
    }
}
