package io.legado.app.core.text.layout.running

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 页眉分区单测：奇偶镜像互换、总页数非法、页号越界钳首末。纯 JVM 夹具。
 */
class SliceTest {

    private val band = RunningBand.of(40f, 30f, 10f, false, true, true)

    // ⑦ 奇页书名 START、卷次 END；偶页两端互换标 mirrored。
    @Test
    fun `even page swaps slots and flagged mirrored`() {
        val odd = Slice.slice(band, pageIndex = 1, totalPages = 10)
        assertEquals(RunningSlot.START, odd.bookTitleSlot)
        assertEquals(RunningSlot.END, odd.volumeSlot)
        assertFalse(odd.mirrored)

        val even = Slice.slice(band, pageIndex = 2, totalPages = 10)
        assertEquals(RunningSlot.END, even.bookTitleSlot)
        assertEquals(RunningSlot.START, even.volumeSlot)
        assertTrue(even.mirrored)
    }

    // ⑧ totalPages ≤0：判 invalid；pageIndex 越界钳到首末页标 clamped。
    @Test
    fun `invalid total pages and out-of-range index clamp`() {
        val invalid = Slice.slice(band, pageIndex = 3, totalPages = 0)
        assertTrue(invalid.invalid)
        assertFalse(invalid.mirrored)

        val underflow = Slice.slice(band, pageIndex = -2, totalPages = 10)
        assertTrue(underflow.clamped)
        assertEquals(1, underflow.pageIndex)

        val overflow = Slice.slice(band, pageIndex = 99, totalPages = 10)
        assertTrue(overflow.clamped)
        assertEquals(10, overflow.pageIndex)
    }

    // 竖排：槽位语义转上下，镜像互换规则不变，竖排标记透传。
    @Test
    fun `vertical band carries mode through slice`() {
        val verticalBand = band.copy(vertical = true)
        val slice = Slice.slice(verticalBand, pageIndex = 2, totalPages = 6)
        assertTrue(slice.vertical)
        assertTrue(slice.mirrored)
        assertEquals(RunningSlot.END, slice.bookTitleSlot)
    }
}
