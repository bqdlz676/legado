package io.legado.app.ui.config.readercore

import io.legado.app.core.host.chapterrule.ChapterRuleStyle
import io.legado.app.core.host.chapterrule.RuleRole
import io.legado.app.core.host.chapterrule.RuleStage
import io.legado.app.ui.config.readercore.bridge.ChapterRuleBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 章节分隔线桥：空态 / 样式层级镜像 / 非法线宽落 Failed。 */
class ChapterRuleBridgeTest {

    @Test
    fun `initial state sits empty`() {
        val bridge = ChapterRuleBridge()
        assertEquals(RuleStage.Empty, bridge.stage())
        assertEquals(RuleRole.PLAIN, bridge.lastMark())
        assertEquals(0, bridge.stats().snapshot()["eventTotal"])
        assertNull(bridge.activeStyle())
    }

    @Test
    fun `dataReady keeps styles and setLevel echoes active level`() {
        val bridge = ChapterRuleBridge()
        bridge.dataReady(
            listOf(ChapterRuleStyle(1, 1.0f, false), ChapterRuleStyle(2, 1.4f, true)),
        )
        val state = bridge.setLevel(2)
        assertEquals(2, state.styles.size)
        assertEquals(2, state.activeLevel)
        assertTrue((bridge.stats().snapshot()["eventTotal"] ?: 0) >= 2)
    }

    @Test
    fun `non-finite weight lands failed`() {
        val bridge = ChapterRuleBridge()
        bridge.dataReady(listOf(ChapterRuleStyle(1, Float.NaN, false)))
        assertEquals(RuleStage.Failed, bridge.stage())
        assertEquals(1, bridge.stats().snapshot()["rejectedCount"])
    }
}
