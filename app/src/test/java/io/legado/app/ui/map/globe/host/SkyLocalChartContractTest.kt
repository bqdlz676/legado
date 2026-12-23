package io.legado.app.ui.map.globe.host

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 局部星图手势收口守卫（纯 JVM，只读源码字面量断言）。
 *
 * 覆盖：局部天区按需下载链路未装配期间，双指阈值手势不挂不消退的伪进度条，
 * 改走一次性未提供提示；宿主把提示回绑到主线程 toast。伪进度常量 / 方法不得回流。
 */
class SkyLocalChartContractTest {

    // 提前声明：Kotlin 属性按声明顺序初始化，晚于使用方会报 must be initialized。
    private val repositoryRoot: File by lazy {
        val userDir = requireNotNull(System.getProperty("user.dir"))
        generateSequence(File(userDir)) { it.parentFile }
            .first { File(it, "app/src/main").isDirectory }
    }

    private val handler = File(repositoryRoot, HANDLER_PATH).readText()
    private val renderer = File(repositoryRoot, RENDERER_PATH).readText()
    private val host = File(repositoryRoot, HOST_PATH).readText()

    @Test
    fun `pinch threshold surfaces unavailable hint instead of fake progress`() {
        assertTrue(handler.contains("onLocalChartUnavailable()"))
        assertFalse(handler.contains("notifyLocalChartRequested()"))
        assertFalse(renderer.contains("LOCAL_CHART_PROGRESS"))
        assertFalse(renderer.contains("notifyLocalChartRequested"))
    }

    @Test
    fun `host binds unavailable hint to main thread toast`() {
        assertTrue(host.contains("onLocalChartUnavailable ="))
        assertTrue(host.contains("context.toastOnUi(\"局部星图尚未提供\")"))
    }


    private companion object {
        const val HANDLER_PATH = "app/src/main/java/io/legado/app/ui/map/globe/host/SkyInputHandler.kt"
        const val RENDERER_PATH = "app/src/main/java/io/legado/app/ui/map/globe/host/SkyCanvasRenderer.kt"
        const val HOST_PATH = "app/src/main/java/io/legado/app/ui/map/globe/host/GlobeScreenHost.kt"
    }
}
