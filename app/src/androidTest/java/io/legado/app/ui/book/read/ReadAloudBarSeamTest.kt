package io.legado.app.ui.book.read

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import io.legado.app.R
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 朗读浮条公开接缝的隔离挂载测试（R46）。
 *
 * 不依赖真实宿主：直接把 [ReadAloudBarContent] 挂到 ComponentActivity 上，用 onNodeWithTag
 * 做在场 / 可点 / 回调断言。回调由测试内 AtomicBoolean 假 lambda 捕获，比旧版「点节点看宿主
 * 反应」更强。生产行为 / 视觉 / 动画未在本测试中改动。
 */
class ReadAloudBarSeamTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private fun barState(showPause: Boolean) = ReadAloudBarUiState(
        isVisible = true,
        showPause = showPause,
        compact = false,
        scale = 1f,
        pauseIconRes = R.drawable.ic_pause_24dp,
        pauseDescRes = R.string.pause,
        barWidthPx = 200,
        barHeightPx = 48,
        offsetX = 0f,
        offsetY = 0f,
        opacity = .9f,
        bgColor = 0xFFFAF3E6.toInt(),
        fgColor = 0xFF3A2E1E.toInt(),
    )

    @Test
    fun pauseNodeMountsAndRoutesToggleAndLongClick() {
        val toggled = AtomicBoolean(false)
        val longStopped = AtomicBoolean(false)
        rule.setContent {
            ReadAloudBarContent(
                state = barState(showPause = true),
                onPauseToggle = { toggled.set(true) },
                onBackToSpeech = {},
                onReadFromHere = {},
                onPauseLongClick = { longStopped.set(true) },
            )
        }
        rule.onNodeWithTag("read_aloud_float_bar_container").assertIsDisplayed()
        rule.onNodeWithTag("iv_pause_aloud").assertIsDisplayed().assertHasClickAction()
        rule.onNodeWithTag("ll_back_to_speech").assertDoesNotExist()
        rule.onNodeWithTag("ll_read_from_here").assertDoesNotExist()

        rule.onNodeWithTag("iv_pause_aloud").performClick()
        assertTrue("暂停钮点击必须回调 onPauseToggle", toggled.get())
        // 长按暂停钮：用作用域成员 down/advanceEventTime/up 显式按下并跨过长按阈值；
        // 为什么：当前 ui-test 源集里 longClick 便捷扩展解析不到，成员序列等价注入一次长按，回调断言不变。
        rule.onNodeWithTag("iv_pause_aloud").performTouchInput {
            down(center)
            advanceEventTime(500)
            up()
        }
        assertTrue("暂停钮长按必须回调 onPauseLongClick", longStopped.get())
    }

    @Test
    fun detachedNodesMountAndRouteBackToSpeechAndReadFromHere() {
        val backToSpeech = AtomicBoolean(false)
        val readFromHere = AtomicBoolean(false)
        rule.setContent {
            ReadAloudBarContent(
                state = barState(showPause = false),
                onPauseToggle = {},
                onBackToSpeech = { backToSpeech.set(true) },
                onReadFromHere = { readFromHere.set(true) },
                onPauseLongClick = {},
            )
        }
        rule.onNodeWithTag("ll_back_to_speech").assertIsDisplayed()
        rule.onNodeWithTag("tv_back_to_speech").assertIsDisplayed()
        rule.onNodeWithTag("ll_read_from_here").assertIsDisplayed()
        rule.onNodeWithTag("tv_read_from_here").assertIsDisplayed()
        rule.onNodeWithTag("iv_pause_aloud").assertDoesNotExist()

        rule.onNodeWithTag("ll_back_to_speech").performClick()
        assertTrue("回到朗读条目点击必须回调 onBackToSpeech", backToSpeech.get())
        rule.onNodeWithTag("ll_read_from_here").performClick()
        assertTrue("从这里读条目点击必须回调 onReadFromHere", readFromHere.get())
    }
}
