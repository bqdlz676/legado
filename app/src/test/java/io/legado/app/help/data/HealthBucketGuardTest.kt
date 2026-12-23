package io.legado.app.help.data

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 纯 JVM 源码守卫：HEALTH5 收口漂移 / 未登记 / 超时三桶明细全量暴露。
 *
 * 为什么是源码守卫：桥接函数直读 HealthBootstrap 全局态，面板是 Compose 组合件，
 * 均不宜进纯 JVM 单测；这里守的是「三桶清单函数在桥接件落地、面板三行引用对应函数」
 * 这一接线事实，改名 / 漏接即红。不引 Android / ui 类型。
 */
class HealthBucketGuardTest {

    private val repositoryRoot: File by lazy {
        val userDir = requireNotNull(System.getProperty("user.dir"))
        generateSequence(File(userDir)) { it.parentFile }
            .first { File(it, "app/src/main").isDirectory }
    }

    @Test
    fun `bridge 暴露漂移未登记超时三桶全量清单`() {
        val bridge = File(
            repositoryRoot,
            "app/src/main/java/io/legado/app/ui/main/DataPackStatusBridge.kt"
        ).readText()
        assertTrue("桥接件缺漂移清单函数", bridge.indexOf("fun driftPaths()") >= 0)
        assertTrue("桥接件缺未登记清单函数", bridge.indexOf("fun unregisteredPaths()") >= 0)
        assertTrue("桥接件缺超时清单函数", bridge.indexOf("fun timeoutPaths()") >= 0)
        assertTrue("漂移桶未对齐 drifted 级别", bridge.indexOf("Issue.LEVEL_DRIFTED") >= 0)
        assertTrue("未登记桶未对齐 unlisted 级别", bridge.indexOf("Issue.LEVEL_UNLISTED") >= 0)
        assertTrue("超时桶未对齐 timeout 级别", bridge.indexOf("Issue.LEVEL_TIMEOUT") >= 0)
    }

    @Test
    fun `面板三行引用三桶清单并按空态收口`() {
        val panel = File(
            repositoryRoot,
            "app/src/main/java/io/legado/app/ui/config/datamanage/DataManagePanel.kt"
        ).readText()
        assertTrue("面板未引用漂移清单", panel.indexOf("DataPackStatusBridge.driftPaths()") >= 0)
        assertTrue("面板未引用未登记清单", panel.indexOf("DataPackStatusBridge.unregisteredPaths()") >= 0)
        assertTrue("面板未引用超时清单", panel.indexOf("DataPackStatusBridge.timeoutPaths()") >= 0)
        assertTrue("漂移行缺空清单收口", panel.indexOf("if (driftPathList.isNotEmpty())") >= 0)
        assertTrue("未登记行缺空清单收口", panel.indexOf("if (unregisteredPathList.isNotEmpty())") >= 0)
        assertTrue("超时行缺空清单收口", panel.indexOf("if (timeoutPathList.isNotEmpty())") >= 0)
        assertTrue("面板缺漂移明细行标题", panel.indexOf("漂移明细（") >= 0)
        assertTrue("面板缺未登记明细行标题", panel.indexOf("未登记明细（") >= 0)
        assertTrue("面板缺超时明细行标题", panel.indexOf("超时明细（") >= 0)
    }
}
