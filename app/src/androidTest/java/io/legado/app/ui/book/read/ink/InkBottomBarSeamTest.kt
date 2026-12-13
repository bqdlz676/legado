package io.legado.app.ui.book.read.ink

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import io.legado.app.ui.book.read.ink.InkBottomBar
import org.junit.Rule
import org.junit.Test

/**
 * 阅读底栏公开组件的隔离挂载测试（R46）。
 *
 * InkBottomBar 本就是公开组合体；这里直接挂载并对目录 / 朗读两个入口做在场断言，
 * 覆盖备忘夹具里 ll_catalog / ll_read_aloud 两项旧 View id 引用。生产行为 / 视觉未改动。
 */
class InkBottomBarSeamTest {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun catalogAndReadAloudActionsDisplayed() {
        rule.setContent {
            InkBottomBar(
                visible = true,
                progress = .5f,
                onCatalog = {},
                onTts = {},
                onMenu = {},
                onSeek = {},
            )
        }
        rule.onNodeWithTag("ll_catalog").assertIsDisplayed()
        rule.onNodeWithTag("ll_read_aloud").assertIsDisplayed()
    }
}
