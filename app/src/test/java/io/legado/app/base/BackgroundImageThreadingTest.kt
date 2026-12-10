package io.legado.app.base

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 背景图加载的线程契约守卫（静态源码闸门）。
 *
 * 背景图解码必须落到 `Dispatchers.IO`，不得阻塞主线程；且回写前先判 `isFinishing`，
 * 页面正在销毁时不再更新背景，避免解绑后触碰视图。
 */
class BackgroundImageThreadingTest {

    @Test
    fun `background image decodes off the main thread`() {
        val source = File("src/main/java/io/legado/app/base/BaseActivity.kt").readText()
        val body = source.substringAfter("open fun upBackgroundImage")
        assertTrue(body.contains("Dispatchers.IO"))
        assertTrue(body.contains("isFinishing"))
    }
}
