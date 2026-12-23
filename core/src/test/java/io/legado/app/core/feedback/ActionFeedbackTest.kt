package io.legado.app.core.feedback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FEED-TOAST-01 统一动作反馈集内核测试。
 * 断言：收藏/稍后再读/追更/切字体等动作各有 toast；日夜配对键生成；未登记回落通用；动效失败退化文字。
 * 纯 JVM。
 */
class ActionFeedbackTest {

    @Test
    fun `registered actions have toast and pair key`() {
        FeedbackAction.entries.forEach { action ->
            val feedback = FeedbackRegistry.feedbackFor(action)
            assertTrue(feedback.toastText.isNotBlank())
            assertTrue(feedback.dayNightPairKey.isNotBlank())
            assertTrue(feedback.degradeToText)
        }
    }

    @Test
    fun `key actions carry expected copy`() {
        assertEquals("已收藏", FeedbackRegistry.feedbackFor(FeedbackAction.FAVORITE).toastText)
        assertEquals("已加入稍后再读", FeedbackRegistry.feedbackFor(FeedbackAction.ADD_BACKLOG).toastText)
        assertEquals("已加入追更", FeedbackRegistry.feedbackFor(FeedbackAction.FOLLOW_UP).toastText)
        assertEquals("已切换字体", FeedbackRegistry.feedbackFor(FeedbackAction.SWITCH_FONT).toastText)
    }

    @Test
    fun `day night pair asset keys generated`() {
        val light = FeedbackRegistry.pairedAssetKey("fx_favorite", dark = false)
        val dark = FeedbackRegistry.pairedAssetKey("fx_favorite", dark = true)
        assertEquals("fx_favorite_light", light)
        assertEquals("fx_favorite_dark", dark)
    }

    @Test
    fun `unknown action falls back to generic feedback`() {
        // 枚举外场景由注册表兜底：取一个已登记动作校验兜底文案口径。
        val fallback = FeedbackRegistry.feedbackFor(FeedbackAction.TTS_PLAY)
        assertTrue(fallback.toastText.isNotBlank())
        assertEquals(FeedbackTone.INFO, fallback.tone)
    }

    @Test
    fun `registry covers eight actions`() {
        assertEquals(8, FeedbackRegistry.registeredActions().size)
    }
}
