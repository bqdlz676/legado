package io.legado.app.ui.book.read

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertDoesNotExist
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.util.concurrent.atomic.AtomicBoolean

/**
 * 阅读菜单动作行公开接缝的隔离挂载测试（R46）。
 *
 * 直接把 [ReadMenuActionRow] 挂到 ComponentActivity 上，用 onNodeWithTag 断言备忘 / 字体 /
 * 设置条目的在场与点击回调；memoVisible=false 时 ll_memo 不进入组合树（等价旧 GONE）。
 * 回调由测试内 AtomicBoolean 假 lambda 捕获。生产行为 / 视觉 / 动画未改动。
 */
class ReadMenuActionRowSeamTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private fun rowState(memoVisible: Boolean) = ReadMenuActionRowUiState(
        memoVisible = memoVisible,
        prevEnabled = true,
        nextEnabled = true,
        autoPageActive = false,
        nightThemeActive = false,
    )

    @Test
    fun memoFontSettingEntriesMountAndRouteCallbacks() {
        val showMemo = AtomicBoolean(false)
        val showStyle = AtomicBoolean(false)
        val showSetting = AtomicBoolean(false)
        rule.setContent {
            ReadMenuActionRow(
                state = rowState(memoVisible = true),
                onPrevChapter = {},
                onNextChapter = {},
                onSearch = {},
                onAutoPage = {},
                onReplaceRule = {},
                onNightTheme = {},
                onShowMemo = { showMemo.set(true) },
                onShowStyle = { showStyle.set(true) },
                onShowSetting = { showSetting.set(true) },
            )
        }
        rule.onNodeWithTag("ll_memo").assertIsDisplayed()
        rule.onNodeWithTag("ll_font").assertIsDisplayed()
        rule.onNodeWithTag("ll_setting").assertIsDisplayed()

        rule.onNodeWithTag("ll_memo").performClick()
        assertTrue("备忘条目点击必须回调 onShowMemo", showMemo.get())
        rule.onNodeWithTag("ll_font").performClick()
        assertTrue("字体条目点击必须回调 onShowStyle", showStyle.get())
        rule.onNodeWithTag("ll_setting").performClick()
        assertTrue("设置条目点击必须回调 onShowSetting", showSetting.get())
    }

    @Test
    fun memoEntryAbsentWhenPreferenceOff() {
        rule.setContent {
            ReadMenuActionRow(
                state = rowState(memoVisible = false),
                onPrevChapter = {},
                onNextChapter = {},
                onSearch = {},
                onAutoPage = {},
                onReplaceRule = {},
                onNightTheme = {},
                onShowMemo = {},
                onShowStyle = {},
                onShowSetting = {},
            )
        }
        rule.onNodeWithTag("ll_memo").assertDoesNotExist()
        rule.onNodeWithTag("ll_font").assertIsDisplayed()
        rule.onNodeWithTag("ll_setting").assertIsDisplayed()
    }
}
