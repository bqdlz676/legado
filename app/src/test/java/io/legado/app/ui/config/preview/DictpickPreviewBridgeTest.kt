package io.legado.app.ui.config.preview

import io.legado.app.core.host.dictpick.PickCandidate
import io.legado.app.core.host.dictpick.PickMark
import io.legado.app.core.host.dictpick.PickSpan
import io.legado.app.core.host.dictpick.PickStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 取词清洗预览桥单测：经 [DictpickPreviewBridge] 对 core `dictpick` Host 做断言。
 * 断言对象为清洗词面 / 归一形态 / 判定标记 / 四态 / 统计计数；改坏行为即变红，不做子串放宽。
 */
class DictpickPreviewBridgeTest {

    private fun bridge() = DictpickPreviewBridge()

    @Test
    fun `initial snapshot is empty with zero stats`() {
        val view = bridge().snapshot()
        assertEquals(PickStage.Empty, view.stage)
        assertTrue(view.word.isEmpty())
        assertTrue(view.passthrough.isEmpty())
        assertNull(view.reason)
        assertEquals(0, view.stats.parses)
        assertEquals(0, view.stats.longest)
    }

    @Test
    fun `plain slice parses unchanged and passthrough keeps raw`() {
        val bridge = bridge()
        val view = bridge.parse("春风", 0, 2)
        assertEquals("春风", view.word)
        assertEquals("春风", view.normalized)
        assertEquals(PickMark.OK, view.mark)
        assertEquals(PickStage.Ready, view.stage)
        assertEquals("春风", view.passthrough)
        assertEquals(1, view.stats.parses)
    }

    @Test
    fun `surrounding punctuation stripped and variant normalized`() {
        val bridge = bridge()
        val view = bridge.parse("「後」", 0, 3)
        assertEquals("後", view.word)
        assertEquals("后", view.normalized)
        assertEquals(PickMark.VARIANT, view.mark)
        // 对照侧留存 app 原始透传片段，不剥标点、不归并。
        assertEquals("「後」", view.passthrough)
        assertEquals(1, view.stats.stripped)
        assertEquals(1, view.stats.variants)
    }

    @Test
    fun `invalid range lands failed with reason and empty word`() {
        val bridge = bridge()
        val view = bridge.parse("abc", -1, 2)
        assertEquals(PickStage.Failed, view.stage)
        assertEquals(PickMark.INVALID, view.mark)
        assertTrue(view.word.isEmpty())
        assertTrue(view.reason != null)
        assertEquals(1, view.stats.invalid)
    }

    @Test
    fun `punctuation only yields empty with reason`() {
        val bridge = bridge()
        val view = bridge.parse("，。！", 0, 3)
        assertEquals(PickStage.Empty, view.stage)
        assertEquals(PickMark.EMPTY, view.mark)
        assertTrue(view.word.isEmpty())
        assertTrue(view.reason != null)
        assertEquals(1, view.stats.empty)
    }

    @Test
    fun `longest candidate wins and passthrough joins raw candidates`() {
        val bridge = bridge()
        val candidates = listOf(
            PickCandidate(raw = "世界", span = PickSpan(0, 2)),
            PickCandidate(raw = "世界觀", span = PickSpan(2, 5)),
        )
        val view = bridge.pickLongest(candidates)
        assertEquals("世界觀", view.word)
        assertEquals("世界、世界觀", view.passthrough)
        assertEquals(1, view.stats.longest)
    }

    @Test
    fun `all blank candidates yield empty`() {
        val bridge = bridge()
        val candidates = listOf(
            PickCandidate(raw = "，", span = PickSpan(0, 1)),
            PickCandidate(raw = "　", span = PickSpan(1, 2)),
        )
        val view = bridge.pickLongest(candidates)
        assertEquals(PickStage.Empty, view.stage)
        assertEquals(PickMark.EMPTY, view.mark)
        assertTrue(view.word.isEmpty())
        assertEquals(1, view.stats.empty)
    }

    @Test
    fun `reset returns to empty stage`() {
        val bridge = bridge()
        bridge.parse("春风", 0, 2)
        val view = bridge.reset()
        assertEquals(PickStage.Empty, view.stage)
        assertTrue(view.word.isEmpty())
        assertNull(view.reason)
    }
}
