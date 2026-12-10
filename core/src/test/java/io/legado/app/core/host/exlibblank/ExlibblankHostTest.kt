package io.legado.app.core.host.exlibblank

import io.legado.app.core.host.exlibblank.BlankKind
import io.legado.app.core.host.exlibblank.ExlibblankEvent
import io.legado.app.core.host.exlibblank.ExlibblankHost
import io.legado.app.core.host.exlibblank.ExlibblankMark
import io.legado.app.core.host.exlibblank.ExlibblankStage
import io.legado.app.core.host.exlibblank.ExlibblankStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 空态判定状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ExlibblankHostTest {

    @Test
    fun `fresh host defaults to none with zero code`() {
        val h = ExlibblankHost()
        assertEquals(BlankKind.NONE, h.state.kind)
        assertEquals(0, h.state.code)
        assertEquals("exlib.blank.none", h.state.copyKey)
    }

    @Test
    fun `plate signature and time all present are ready`() {
        val h = ExlibblankHost()
        h.dispatch(ExlibblankEvent.Detect(plateW = 120, plateH = 80, signLen = 5, hasTime = true))
        assertEquals(BlankKind.NONE, h.state.kind)
        assertEquals(ExlibblankStage.Ready, h.stage)
        assertEquals(ExlibblankMark.PLAIN, h.lastMark)
        assertEquals(1, h.stats.readyCount)
    }

    @Test
    fun `zero plate width is plate zero blank`() {
        val h = ExlibblankHost()
        h.dispatch(ExlibblankEvent.Detect(plateW = 0, plateH = 80, signLen = 5, hasTime = true))
        // 第 3/4 轮 was 为旧主件行为（落 NONE），当前实现已修正：宽 0 判 PLATE_ZERO（ExlibblankHost:69-70）
        assertEquals(BlankKind.PLATE_ZERO, h.state.kind)
        assertEquals(1, h.state.code)
    }

    @Test
    fun `zero plate height is plate zero blank`() {
        val h = ExlibblankHost()
        h.dispatch(ExlibblankEvent.Detect(plateW = 120, plateH = 0, signLen = 5, hasTime = true))
        // 第 3/4 轮 was 为旧主件行为（落 NONE），当前实现已修正：高 0 判 PLATE_ZERO（ExlibblankHost:69-70）
        assertEquals(BlankKind.PLATE_ZERO, h.state.kind)
        assertEquals(1, h.state.code)
    }

    @Test
    fun `zero signature length is sign empty blank`() {
        val h = ExlibblankHost()
        h.dispatch(ExlibblankEvent.Detect(plateW = 120, plateH = 80, signLen = 0, hasTime = true))
        // 第 3/4 轮 was 为旧主件行为（落 NONE），当前实现已修正：笔迹 0 判 SIGN_EMPTY（ExlibblankHost:71）
        assertEquals(BlankKind.SIGN_EMPTY, h.state.kind)
        assertEquals(2, h.state.code)
    }

    @Test
    fun `missing timestamp is time missing blank`() {
        val h = ExlibblankHost()
        h.dispatch(ExlibblankEvent.Detect(plateW = 120, plateH = 80, signLen = 5, hasTime = false))
        // 第 3/4 轮 was 为旧主件行为（落 NONE），当前实现已修正：缺时间戳判 TIME_MISSING（ExlibblankHost:72）
        assertEquals(BlankKind.TIME_MISSING, h.state.kind)
        assertEquals(3, h.state.code)
    }

    @Test
    fun `plate zero wins over sign empty and missing time`() {
        val h = ExlibblankHost()
        h.dispatch(ExlibblankEvent.Detect(plateW = 0, plateH = 0, signLen = 0, hasTime = false))
        // 第 3/4 轮 was 为旧主件行为（落 NONE），当前实现已修正：票尺寸为 0 优先 PLATE_ZERO（ExlibblankHost:69-70,17）
        assertEquals(BlankKind.PLATE_ZERO, h.state.kind)
    }

    @Test
    fun `sign empty wins over missing time`() {
        val h = ExlibblankHost()
        h.dispatch(ExlibblankEvent.Detect(plateW = 120, plateH = 80, signLen = 0, hasTime = false))
        // 第 3/4 轮 was 为旧主件行为（落 NONE），当前实现已修正：SIGN_EMPTY 优先于时间缺失（ExlibblankHost:71-72）
        assertEquals(BlankKind.SIGN_EMPTY, h.state.kind)
    }

    @Test
    fun `negative plate width rejects and fails`() {
        val h = ExlibblankHost()
        h.dispatch(ExlibblankEvent.Detect(plateW = -1, plateH = 80, signLen = 5, hasTime = true))
        assertEquals(ExlibblankStage.Failed, h.stage)
        assertEquals(ExlibblankMark.REJECTED, h.lastMark)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `negative signature length rejects and fails`() {
        val h = ExlibblankHost()
        h.dispatch(ExlibblankEvent.Detect(plateW = 120, plateH = 80, signLen = -3, hasTime = true))
        assertEquals(ExlibblankStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `any blank kind lands in empty stage`() {
        val h = ExlibblankHost()
        h.dispatch(ExlibblankEvent.Detect(plateW = 0, plateH = 80, signLen = 5, hasTime = true))
        assertEquals(ExlibblankStage.Empty, h.stage)
        assertEquals(ExlibblankMark.BLANK, h.lastMark)
        assertEquals(1, h.stats.blankCount)
    }

    @Test
    fun `sign empty copy key is concrete`() {
        val h = ExlibblankHost()
        h.dispatch(ExlibblankEvent.Detect(plateW = 120, plateH = 80, signLen = 0, hasTime = true))
        // 第 3/4 轮 was 为旧主件行为（键 none），当前实现已修正：SIGN_EMPTY 文案键（ExlibblankHost:109,124）
        assertEquals("exlib.blank.sign_empty", h.state.copyKey)
    }

    @Test
    fun `plate zero suggestion is concrete`() {
        val h = ExlibblankHost()
        h.dispatch(ExlibblankEvent.Detect(plateW = 0, plateH = 80, signLen = 5, hasTime = true))
        // 第 3/4 轮 was 为旧主件行为（建议「票面齐备」），当前实现已修正：PLATE_ZERO 建议（ExlibblankHost:108,123）
        assertEquals("重新量取票宽票高后再落框", h.state.suggestion)
    }

    @Test
    fun `reset returns to none and empty stage`() {
        val h = ExlibblankHost()
        h.dispatch(ExlibblankEvent.Detect(plateW = 0, plateH = 80, signLen = 5, hasTime = true))
        h.dispatch(ExlibblankEvent.Reset)
        assertEquals(BlankKind.NONE, h.state.kind)
        assertEquals(ExlibblankStage.Empty, h.stage)
    }

    @Test
    fun `time missing suggestion is concrete`() {
        val h = ExlibblankHost()
        h.dispatch(ExlibblankEvent.Detect(plateW = 120, plateH = 80, signLen = 5, hasTime = false))
        // 第 3/4 轮 was 为旧主件行为（建议「票面齐备」），当前实现已修正：TIME_MISSING 建议（ExlibblankHost:110,125）
        assertEquals("补齐封笔时间戳再判效期", h.state.suggestion)
    }

    @Test
    fun `stats snapshot empty baseline is all zero`() {
        val h = ExlibblankHost()
        val snap = h.stats.snapshot()
        assertTrue(snap.values.all { it == 0 })
        val emptySnap = ExlibblankStats.Empty.snapshot()
        assertEquals(0, emptySnap["eventTotal"])
    }

    // 对账 · 复位只回默认面孔，事件总数与空态计数保留。
    @Test
    fun `reset keeps accumulated blank stats`() {
        val h = ExlibblankHost()
        h.dispatch(ExlibblankEvent.Detect(plateW = 0, plateH = 80, signLen = 5, hasTime = true))
        h.dispatch(ExlibblankEvent.Reset)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.blankCount)
    }

    // 对账 · Failed 之后的探测被挡回，拒数再计一次，状态不被覆盖。
    @Test
    fun `failed stage rejects later detect again`() {
        val h = ExlibblankHost()
        h.dispatch(ExlibblankEvent.Detect(plateW = -1, plateH = 80, signLen = 5, hasTime = true))
        h.dispatch(ExlibblankEvent.Detect(plateW = 120, plateH = 80, signLen = 5, hasTime = true))
        assertEquals(ExlibblankStage.Failed, h.stage)
        assertEquals(2, h.stats.rejectedCount)
    }
}
