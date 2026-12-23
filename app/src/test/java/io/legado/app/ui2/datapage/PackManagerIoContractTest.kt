package io.legado.app.ui2.datapage

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 数据馆主线程 IO 守卫（纯 JVM，只读源码字面量断言）。
 *
 * 覆盖：深校验 / 移除 / 清单快照三个入口挂 IO 调度；页面侧重校验 / 移除 / 勾选落偏好
 * 均在 IO 块内执行，结果回主线程再刷新。旧的主线程直接读盘 / 哈希 / 删件写法不得回流。
 */
class PackManagerIoContractTest {

    // 提前声明：Kotlin 属性按声明顺序初始化，晚于使用方会报 must be initialized。
    private val repositoryRoot: File by lazy {
        val userDir = requireNotNull(System.getProperty("user.dir"))
        generateSequence(File(userDir)) { it.parentFile }
            .first { File(it, "app/src/main").isDirectory }
    }

    private val controller = File(repositoryRoot, CONTROLLER_PATH).readText()
    private val screen = File(repositoryRoot, SCREEN_PATH).readText()

    @Test
    fun `controller verify remove snapshot run on IO dispatcher`() {
        assertTrue(controller.contains("suspend fun snapshot(): List<PackView> = withContext(Dispatchers.IO)"))
        assertTrue(controller.contains("suspend fun verify(packId: String): VerifyOutcome = withContext(Dispatchers.IO)"))
        assertTrue(controller.contains("suspend fun remove(packId: String): ActionResult = withContext(Dispatchers.IO)"))
    }

    @Test
    fun `screen wraps verify remove and chosen toggle in IO`() {
        assertTrue(screen.contains("withContext(Dispatchers.IO)"))
        assertTrue(screen.contains("PackManagerController.verify(row.packId)"))
        assertTrue(screen.contains("PackManagerController.remove(row.packId)"))
        assertTrue(screen.contains("PackRuntime.setChosen(row.packId, !row.chosen)"))
        // 快照装配经 IO 块取回，状态回主线程回填。
        assertTrue(screen.contains("runCatching { PackManagerController.snapshot() }"))
    }


    private companion object {
        const val CONTROLLER_PATH = "app/src/main/java/io/legado/app/ui2/datapage/PackManagerController.kt"
        const val SCREEN_PATH = "app/src/main/java/io/legado/app/ui2/datapage/DataStoreScreen.kt"
    }
}
