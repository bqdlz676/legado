package io.legado.app.core.text.layout.colcap

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 列容量折算自检内核单测：格单位兜底与钳制、当量累加、列高溢出、脏几何量、不变量、
 * 三种标点策略、码点边界切分、空文本与策略回落、多列均衡、统计快照逐项复算。
 * 纯 JVM 夹具，不读资产、不联网、不依赖既有包。
 */
class ColCapKernelTest {

    private val capacity = Capacity()
    private val fit = Fit()
    private val balance = Balance()

    /** ① 未知种类归 FULL 并标 assumed；当量按全角 1 计。 */
    @Test
    fun `unknown kind falls back to full and marked assumed`() {
        val cell = Cell.of(CellKind.UNKNOWN, 0.5)

        assertEquals(CellKind.FULL, cell.kind)
        assertTrue(cell.invalid)
        assertTrue(cell.assumed)
        assertFalse(cell.clamped)
        assertEquals(1.0, cell.cells, 1e-9)
    }

    /** ② 比例越出 (0,1) 钳回该种类默认比例并标 clamped。 */
    @Test
    fun `out of range ratio clamps to default and marked clamped`() {
        val high = Cell.of(CellKind.SMALL, 1.5)
        assertTrue(high.invalid)
        assertTrue(high.clamped)
        assertEquals(0.5, high.spanRatio, 1e-9)

        val negative = Cell.of(CellKind.HALF, -0.2)
        assertTrue(negative.invalid)
        assertTrue(negative.clamped)
        assertEquals(0.5, negative.spanRatio, 1e-9)

        val finite = Cell.of(CellKind.SMALL, 0.6)
        assertFalse(finite.invalid)
        assertFalse(finite.clamped)
    }

    /** ③ 全角 1、半角 0.5、小字按比例、记号 0 累加。 */
    @Test
    fun `accumulates full half small mark equivalents`() {
        val cells = listOf(
            Cell.of(CellKind.FULL, 1.0),
            Cell.of(CellKind.HALF, 0.5),
            Cell.of(CellKind.SMALL, 0.6),
            Cell.of(CellKind.MARK, 0.0),
        )

        assertEquals(1.0, cells[0].cells, 1e-9)
        assertEquals(0.5, cells[1].cells, 1e-9)
        assertEquals(0.6, cells[2].cells, 1e-9)
        assertEquals(0.0, cells[3].cells, 1e-9)

        val result = capacity.capacity(40.0, 16.0, cells)
        assertFalse(result.overflow)
        assertFalse(result.invalid)
        assertEquals(2.1, result.capacity, 1e-9)
    }

    /** ④ 累加超列高标 overflow，返可放当量与剩余；请求当量含顶出格。 */
    @Test
    fun `overflow marks and returns placeable equivalents and remainder`() {
        val cells = listOf(
            Cell.of(CellKind.FULL, 1.0),
            Cell.of(CellKind.FULL, 1.0),
            Cell.of(CellKind.FULL, 1.0),
        )

        val result = capacity.capacity(40.0, 16.0, cells)

        assertTrue(result.overflow)
        assertFalse(result.invalid)
        assertEquals(2.0, result.capacity, 1e-9)
        assertEquals(8.0, result.remainderPx, 1e-9)
        assertEquals(3.0, result.requested, 1e-9)
    }

    /** ⑤ 列高或全角字尺寸 ≤0（含非有限）判 invalid，返 0。 */
    @Test
    fun `non positive geometry invalid returns zero`() {
        val cells = listOf(Cell.of(CellKind.FULL, 1.0))

        val zeroHeight = capacity.capacity(0.0, 16.0, cells)
        assertTrue(zeroHeight.invalid)
        assertEquals(0.0, zeroHeight.capacity, 1e-9)

        val negativeSize = capacity.capacity(32.0, -1.0, cells)
        assertTrue(negativeSize.invalid)
        assertEquals(0.0, negativeSize.capacity, 1e-9)

        val nanHeight = capacity.capacity(Double.NaN, 16.0, cells)
        assertTrue(nanHeight.invalid)
    }

    /** ⑥ 不变量：可放当量 × 全角字尺寸 ≤ 列高。 */
    @Test
    fun `placed equivalents times char size never exceeds column height`() {
        val cases = listOf(
            Triple(40.0, 16.0, listOf(Cell.of(CellKind.FULL, 1.0))),
            Triple(32.0, 16.0, listOf(Cell.of(CellKind.HALF, 0.5), Cell.of(CellKind.HALF, 0.5))),
            Triple(100.0, 20.0, listOf(Cell.of(CellKind.SMALL, 0.7))),
        )
        for ((height, charSize, cells) in cases) {
            val result = capacity.capacity(height, charSize, cells)
            assertFalse(result.invalid)
            assertTrue(result.capacity * charSize <= height + 1e-9)
        }
    }

    /** ⑦ STRICT / LOOSE / HALF 三策略各生效：标点当量 1 / 0 / 0.5。 */
    @Test
    fun `three punct policies take effect`() {
        val text = "A，"

        val strict = fit.fit(text, 200.0, 16.0, PunctPolicy.STRICT)
        assertTrue(strict.fits)
        assertEquals(2.0, strict.consumed, 1e-9)

        val half = fit.fit(text, 200.0, 16.0, PunctPolicy.HALF)
        assertTrue(half.fits)
        assertEquals(1.5, half.consumed, 1e-9)

        val loose = fit.fit(text, 200.0, 16.0, PunctPolicy.LOOSE)
        assertTrue(loose.fits)
        assertEquals(1.0, loose.consumed, 1e-9)
    }

    /** ⑧ 放不下标 cut，返最大可放字符数；按码点边界切，不劈代理对。 */
    @Test
    fun `cut returns max placeable codepoints without splitting surrogate pair`() {
        // 你 好 😀(代理对) 世 界：UTF-16 长 6，码点 5；表情在第三码点。
        val text = "你好😀世界"
        assertEquals(5, text.codePointCount(0, text.length))

        val result = fit.fit(text, 32.0, 16.0, PunctPolicy.HALF)

        assertTrue(result.cut)
        assertFalse(result.fits)
        assertEquals(2, result.placeable)
        assertEquals(5, result.totalCodePoints)
        assertEquals(3, result.totalCodePoints - result.placeable)
    }

    /** ⑨ 空文本标 empty；策略未知回落 HALF 并标 assumed。 */
    @Test
    fun `empty text marked empty and unknown policy falls back half assumed`() {
        val empty = fit.fit("", 200.0, 16.0, PunctPolicy.STRICT)
        assertTrue(empty.empty)
        assertEquals(0, empty.placeable)

        val unknown = fit.fit("，", 200.0, 16.0, PunctPolicy.UNKNOWN)
        assertTrue(unknown.invalid)
        assertTrue(unknown.assumed)
        // 回落 HALF：标点 0.5 当量。
        assertEquals(0.5, unknown.consumed, 1e-9)
    }

    /** ⑩ 均衡取最小标 minBound；差超上限标 ragged 给差；空表标 empty；负容量跳过标 skipped。 */
    @Test
    fun `balance min bound ragged empty and skipped`() {
        val steady = balance.balance(listOf(4.0, 3.0, 5.0))
        assertTrue(steady.minBound)
        assertFalse(steady.ragged)
        assertEquals(3.0, steady.unified, 1e-9)
        assertEquals(2.0, steady.raggedGap, 1e-9)
        assertEquals(0, steady.skippedCount)

        val ragged = balance.balance(listOf(3.0, 6.0))
        assertTrue(ragged.ragged)
        assertEquals(3.0, ragged.raggedGap, 1e-9)
        assertEquals(3.0, ragged.unified, 1e-9)

        val empty = balance.balance(emptyList())
        assertTrue(empty.empty)
        assertEquals(0.0, empty.unified, 1e-9)

        val skipped = balance.balance(listOf(2.0, -1.0, 3.0))
        assertFalse(skipped.empty)
        assertEquals(1, skipped.skippedCount)
        assertEquals(2, skipped.acceptedCount)
        assertEquals(2.0, skipped.unified, 1e-9)
    }

    /** ⑪ 统计快照与录入输入逐项一致。 */
    @Test
    fun `stats snapshot matches recorded input`() {
        val stats = ColCapStats()

        stats.record(Cell.of(CellKind.FULL, 1.0))
        stats.record(Cell.of(CellKind.HALF, 0.5))
        stats.record(Cell.of(CellKind.SMALL, 0.6))
        stats.record(Cell.of(CellKind.MARK, 0.0))
        stats.record(Cell.of(CellKind.UNKNOWN, 0.5))
        stats.record(Cell.of(CellKind.SMALL, -1.0))

        val okCapacity = capacity.capacity(
            40.0, 16.0, listOf(Cell.of(CellKind.FULL, 1.0), Cell.of(CellKind.SMALL, 0.6)),
        )
        stats.record(okCapacity)
        stats.record(capacity.capacity(0.0, 16.0, emptyList()))

        stats.record(fit.fit("A，", 200.0, 16.0, PunctPolicy.HALF))
        stats.record(fit.fit("你好😀世界", 32.0, 16.0, PunctPolicy.HALF))
        stats.record(fit.fit("", 200.0, 16.0, PunctPolicy.HALF))

        stats.record(balance.balance(listOf(2.0, -1.0, 3.0)))

        val snap = stats.snapshot()

        assertEquals(2, snap.columnCount)
        assertEquals(2, snap.fullCount)
        assertEquals(1, snap.halfCount)
        assertEquals(2, snap.smallCount)
        assertEquals(1, snap.markCount)
        assertEquals(3, snap.invalidCount)
        assertEquals(1, snap.assumedCount)
        assertEquals(1, snap.clampedCount)
        assertEquals(0, snap.overflowCount)
        assertEquals(1, snap.fitsCount)
        assertEquals(1, snap.cutCount)
        assertEquals(1, snap.emptyCount)
        assertEquals(1, snap.minBoundCount)
        assertEquals(0, snap.raggedCount)
        assertEquals(1, snap.skippedCount)
        assertEquals(1.6, snap.averageCapacity, 1e-9)
        assertEquals(1.6, snap.minCapacity, 1e-9)
        assertEquals(14.4, snap.maxRemainder, 1e-9)
        assertEquals(3, snap.totalCutChars)
    }
}
