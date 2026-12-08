package io.legado.app.lib.theme

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 工具栏底色选择纯计算单测（纯 JVM，只用 org.junit；夹具色值在测试内定义）。
 *
 * 口径：透明栏取背景色保证内容可见，非透明栏取主色；两条分支各落一个具体色值断言。
 */
class ToolbarContrastTest {

    @Test
    fun transparentToolbarUsesVisibleContentBackground() {
        assertEquals(
            LIGHT_BACKGROUND,
            toolbarBackgroundColor(true, DARK_PRIMARY, LIGHT_BACKGROUND)
        )
        assertEquals(
            DARK_PRIMARY,
            toolbarBackgroundColor(false, DARK_PRIMARY, LIGHT_BACKGROUND)
        )
    }

    private companion object {
        val DARK_PRIMARY = 0xFF121212.toInt()
        val LIGHT_BACKGROUND = 0xFFFAFAFA.toInt()
    }
}
