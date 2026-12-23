package io.legado.app.ui2.datapage

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * HEALTH4 收口守卫（纯 JVM，只读源码做字面量断言，不实例化 Activity / Compose）。
 *
 * 覆盖：
 * - 数据馆页「重新体检」按钮接到 [DataPackStatusBridge.reinspect]，桥接件确有 suspend 入口；
 * - 体检收口后回读摘要与清单快照（刷新路径存在），跨页 Resume 回读最新一轮报告；
 * - 新接线不引入内联十六进制颜色，色值仍走 LocalSkin token。
 */
class DataStoreReinspectGuardTest {

    @Test
    fun `data hall wires reinspect call to status bridge`() {
        val screen = File(repositoryRoot, SCREEN_PATH).readText()
        val bridge = File(repositoryRoot, BRIDGE_PATH).readText()
        assertTrue("数据馆页应调用桥接件重新体检入口", screen.contains("DataPackStatusBridge.reinspect()"))
        assertTrue("桥接件应声明 suspend reinspect 入口", bridge.contains("suspend fun reinspect()"))
    }

    @Test
    fun `reinspect completion rereads summary and snapshot on resume`() {
        val screen = File(repositoryRoot, SCREEN_PATH).readText()
        assertTrue("收口后应回读体检摘要", screen.contains("healthSummaryLine()"))
        assertTrue("收口后应回读清单快照", screen.contains("refresh()"))
        assertTrue("Resume 时应重新订阅生命周期回读", screen.contains("ON_RESUME"))
        assertTrue("新接线不得内联十六进制颜色", !screen.contains("Color(0x"))
    }

    private val repositoryRoot: File by lazy {
        val userDir = requireNotNull(System.getProperty("user.dir"))
        generateSequence(File(userDir)) { it.parentFile }
            .first { File(it, "app/src/main").isDirectory }
    }

    private companion object {
        const val SCREEN_PATH = "app/src/main/java/io/legado/app/ui2/datapage/DataStoreScreen.kt"
        const val BRIDGE_PATH = "app/src/main/java/io/legado/app/ui/main/DataPackStatusBridge.kt"
    }
}
