package io.legado.app.core.host.inlayblank

import io.legado.app.core.host.inlayblank.BlankKind
import io.legado.app.core.host.inlayblank.BlankQuery
import io.legado.app.core.host.inlayblank.InlayblankHost
import io.legado.app.core.host.inlayblank.InlayblankStage
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 空态核查单测：逐条对照判据，断言均为具体值——改坏行为即变红。
 */
class InlayblankHostTest {

    private fun run(host: InlayblankHost, w: Int, c: Int, glue: Int, nowMs: Long = 0L) {
        host.evaluate(BlankQuery(w, c, glue, nowMs))
    }

    @Test
    fun `width zero reports width empty copy`() {
        val h = InlayblankHost()
        run(h, 0, 3, 100)
        assertEquals(InlayblankStage.Empty, h.stage)
        assertEquals(BlankKind.WidthZero, h.state.kind)
        assertEquals(KEY_WIDTH_ZERO, h.state.copyKey)
        assertEquals("请先量取嵌片宽度再落刀", h.state.advice)
    }

    @Test
    fun `cover illegal reports cover empty copy`() {
        val h = InlayblankHost()
        run(h, 20, 0, 100)
        assertEquals(InlayblankStage.Empty, h.stage)
        assertEquals(BlankKind.CoverIllegal, h.state.kind)
        assertEquals(KEY_COVER_ILLEGAL, h.state.copyKey)
        assertEquals("封厚必须大于零，请复核面料厚度", h.state.advice)
    }

    @Test
    fun `glue zero reports glue empty copy`() {
        val h = InlayblankHost()
        run(h, 20, 3, 0)
        assertEquals(InlayblankStage.Empty, h.stage)
        assertEquals(BlankKind.GlueZero, h.state.kind)
        assertEquals(KEY_GLUE_ZERO, h.state.copyKey)
        assertEquals("胶量为零，请补注粘接胶量", h.state.advice)
    }

    @Test
    fun `width zero wins over cover illegal in priority`() {
        val h = InlayblankHost()
        run(h, 0, 0, 100)
        assertEquals(BlankKind.WidthZero, h.state.kind)
    }

    @Test
    fun `cover illegal wins over glue zero in priority`() {
        val h = InlayblankHost()
        run(h, 20, 0, 0)
        assertEquals(BlankKind.CoverIllegal, h.state.kind)
    }

    @Test
    fun `low glue below threshold degrades`() {
        val h = InlayblankHost()
        run(h, 20, 3, 30)
        assertEquals(InlayblankStage.Degraded, h.stage)
        assertEquals(BlankKind.None, h.state.kind)
    }

    @Test
    fun `glue fifty is ready boundary`() {
        val h = InlayblankHost()
        run(h, 20, 3, 50)
        assertEquals(InlayblankStage.Ready, h.stage)
        assertEquals("三项齐备", h.state.reason)
    }

    @Test
    fun `glue forty nine is degraded boundary`() {
        val h = InlayblankHost()
        run(h, 20, 3, 49)
        assertEquals(InlayblankStage.Degraded, h.stage)
    }

    @Test
    fun `negative width fails`() {
        val h = InlayblankHost()
        run(h, -1, 3, 100)
        assertEquals(InlayblankStage.Failed, h.stage)
    }

    @Test
    fun `negative cover fails`() {
        val h = InlayblankHost()
        run(h, 20, -2, 100)
        assertEquals(InlayblankStage.Failed, h.stage)
    }

    @Test
    fun `negative glue fails`() {
        val h = InlayblankHost()
        run(h, 20, 3, -3)
        assertEquals(InlayblankStage.Failed, h.stage)
    }

    @Test
    fun `glue over upper bound fails`() {
        val h = InlayblankHost()
        run(h, 20, 3, 1001)
        assertEquals(InlayblankStage.Failed, h.stage)
    }

    @Test
    fun `stats count each empty kind separately`() {
        val h = InlayblankHost()
        run(h, 0, 3, 100)
        run(h, 20, 0, 100)
        run(h, 20, 3, 0)
        run(h, 20, 3, 50)
        assertEquals(4, h.stats.eventTotal)
        assertEquals(3, h.stats.emptyCount)
        assertEquals(1, h.stats.readyCount)
        assertEquals(1, h.stats.widthZeroCount)
        assertEquals(1, h.stats.coverIllegalCount)
        assertEquals(1, h.stats.glueZeroCount)
    }

    @Test
    fun `copy key constants are stable`() {
        assertEquals("inlay.blank.width.zero", KEY_WIDTH_ZERO)
        assertEquals("inlay.blank.cover.illegal", KEY_COVER_ILLEGAL)
        assertEquals("inlay.blank.glue.zero", KEY_GLUE_ZERO)
    }

    @Test
    fun `ready report carries empty copy fields`() {
        val h = InlayblankHost()
        run(h, 20, 3, 80)
        assertEquals("", h.state.copyKey)
        assertEquals("", h.state.advice)
    }

    @Test
    fun `degraded report carries low glue advice`() {
        val h = InlayblankHost()
        run(h, 20, 3, 20)
        assertEquals("胶量偏少，建议补足到五十以上", h.state.advice)
    }
}
