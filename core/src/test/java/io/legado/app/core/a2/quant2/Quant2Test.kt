package io.legado.app.core.a2.quant2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * quant2 三件（Model / Quant2 / Quant2Stats2）纯 JVM 单测。
 *
 * 口径回源生产件 KDoc：均匀量化就近落级、级代表值 round(k·255/(levels−1))；
 * 位深降级按位掩码保留高位；误差记「原值 − 回代值」；越界标 CLAMPED，级数 / 位深退化标 INVALID。
 * 每条用例标注「改坏哪条规则会让它红」。
 */
class Quant2Test {

    private val black = 0xFF000000.toInt()
    private val white = 0xFFFFFFFF.toInt()
    private val midGray = 0xFF808080.toInt()

    // ── 正例 ──────────────────────────────────────────────

    /** 正例：128 量化到 4 级落第 2 级，回代 170，误差 −42，PLAIN。 */
    @Test
    fun scalarMidLevelQuarter() {
        val s = Quant2.scalar(128, 4)
        assertEquals(2, s.level)
        assertEquals(170, s.reconstructed)
        assertEquals(-42, s.error)
        assertEquals(Quant2Mark2.PLAIN, s.mark)
    }

    /** 正例：0 量化到 2 级落第 0 级，回代 0，误差 0。 */
    @Test
    fun scalarEndpointZero() {
        val s = Quant2.scalar(0, 2)
        assertEquals(0, s.level)
        assertEquals(0, s.reconstructed)
        assertEquals(0, s.error)
        assertEquals(Quant2Mark2.PLAIN, s.mark)
    }

    /** 正例：中灰 RGB 三轴 4 级量化，回代 0xFFAAAAAA，三通道误差均 −42。 */
    @Test
    fun colorQuarterLevelsMidGray() {
        val c = Quant2.quantizeColor(midGray, 4)
        assertEquals(0xFFAAAAAA.toInt(), c.argb)
        assertEquals(midGray, c.sourceArgb)
        assertEquals(listOf(-42, -42, -42), c.channelErrors)
        assertEquals(Quant2Mark2.PLAIN, c.mark)
    }

    /** 正例：白色 4 位深降级，每通道留高 4 位 → 240，误差 15，回代 0xFFF0F0F0。 */
    @Test
    fun depthDowngradeFourBitsWhite() {
        val d = Quant2.downgradeDepth(white, 4)
        assertEquals(0xFFF0F0F0.toInt(), d.argb)
        assertEquals(white, d.sourceArgb)
        assertEquals(4, d.keptBits)
        assertEquals(listOf(15, 15, 15), d.channelErrors)
        assertEquals(Quant2Mark2.PLAIN, d.mark)
    }

    /** 正例：纯黑到纯白 RGB 曼哈顿距离为 255×3=765。 */
    @Test
    fun errorMagnitudeBlackWhite() {
        assertEquals(765, Quant2.errorMagnitude(black, white))
    }

    // ── 边界 ──────────────────────────────────────────────

    /** 边界：255 量化到 2 级落第 1 级，回代 255，误差 0。 */
    @Test
    fun scalarEndpointMax() {
        val s = Quant2.scalar(255, 2)
        assertEquals(1, s.level)
        assertEquals(255, s.reconstructed)
        assertEquals(0, s.error)
        assertEquals(Quant2Mark2.PLAIN, s.mark)
    }

    /** 边界：负值先钳回 0 再量化，标 CLAMPED，回代 0。 */
    @Test
    fun scalarNegativeClamped() {
        val s = Quant2.scalar(-10, 4)
        assertEquals(0, s.reconstructed)
        assertEquals(0, s.error)
        assertEquals(Quant2Mark2.CLAMPED, s.mark)
    }

    /** 边界：超 255 先钳回 255 再量化，标 CLAMPED，回代 255。 */
    @Test
    fun scalarOverMaxClamped() {
        val s = Quant2.scalar(300, 4)
        assertEquals(255, s.reconstructed)
        assertEquals(0, s.error)
        assertEquals(Quant2Mark2.CLAMPED, s.mark)
    }

    /** 边界：0xFF123456 按 5 位降级，掩码 0xE0 → R16/G48/B80，回代 0xFF103050，误差 [2,4,6]。 */
    @Test
    fun depthDowngradeFiveBitsMixed() {
        val d = Quant2.downgradeDepth(0xFF123456.toInt(), 5)
        assertEquals(0xFF103050.toInt(), d.argb)
        assertEquals(5, d.keptBits)
        assertEquals(listOf(2, 4, 6), d.channelErrors)
        assertEquals(Quant2Mark2.PLAIN, d.mark)
    }

    /** 边界：批量量化顺序与入参对齐；统计快照逐项对账，空基线全零。 */
    @Test
    fun statsRecorderSnapshotAccumulates() {
        val batch = Quant2.quantizeBatch(listOf(black, white), 4)
        assertEquals(2, batch.size)
        assertEquals(black, batch[0].argb)

        val recorder = Quant2Stats2Recorder()
        recorder.recordColor(Quant2.quantizeColor(midGray, 4))
        recorder.recordDepth(Quant2.downgradeDepth(white, 4))
        val snap = recorder.snapshot()
        assertEquals(2, snap.rounds)
        assertEquals(1, snap.colorRounds)
        assertEquals(1, snap.depthRounds)
        assertEquals(2, snap.plainCount)
        assertEquals(0, snap.invalidCount)
        // 中灰 4 级误差 42×3=126；白 4 位误差 15×3=45；合计 171。
        assertEquals(171, snap.totalAbsError)
        assertTrue(Quant2Stats2.Empty.rounds == 0L && Quant2Stats2.Empty.totalAbsError == 0L)
    }

    // ── 非法 ──────────────────────────────────────────────

    /** 非法：级数为 1 无法成级，标 INVALID，回执占位 0。 */
    @Test
    fun scalarInvalidLevelsOne() {
        val s = Quant2.scalar(128, 1)
        assertEquals(0, s.reconstructed)
        assertEquals(0, s.level)
        assertEquals(Quant2Mark2.INVALID, s.mark)
    }

    /** 非法：级数为 0 同属退化口径，标 INVALID。 */
    @Test
    fun scalarInvalidLevelsZero() {
        val s = Quant2.scalar(128, 0)
        assertEquals(Quant2Mark2.INVALID, s.mark)
    }

    /** 非法：色量化级数 <2，标 INVALID，通道误差列表为空。 */
    @Test
    fun colorInvalidLevelsOne() {
        val c = Quant2.quantizeColor(midGray, 1)
        assertTrue(c.channelErrors.isEmpty())
        assertEquals(Quant2Mark2.INVALID, c.mark)
    }

    /** 非法：位深 0 越界，标 INVALID，通道误差列表为空。 */
    @Test
    fun depthInvalidBitsZero() {
        val d = Quant2.downgradeDepth(midGray, 0)
        assertTrue(d.channelErrors.isEmpty())
        assertEquals(Quant2Mark2.INVALID, d.mark)
    }

    /** 非法：位深 9 超过 8 位通道，标 INVALID。 */
    @Test
    fun depthInvalidBitsNine() {
        val d = Quant2.downgradeDepth(midGray, 9)
        assertEquals(Quant2Mark2.INVALID, d.mark)
    }
}
