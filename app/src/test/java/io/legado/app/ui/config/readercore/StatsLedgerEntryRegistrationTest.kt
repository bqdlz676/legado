package io.legado.app.ui.config.readercore

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 统计与台账域三入口注册点单测（纯 JVM，无 Compose / Android 依赖）。
 *
 * 生产侧注册清单即 [ReaderCorePanelRoute] 枚举；本类盯住其中统计 / 台账三入口：
 * [TIMER_WEEK_LEDGER]（周账视图）、[PROGRESS_LEDGER]（阅读进度台账）、
 * [STAT_REPORT]（环比报表）。断言链路：
 *  - 三入口都在枚举注册集合内，byId 反查一致；
 *  - 标题 / 摘要 / 搜索别名非空；
 *  - 面板宿主 [ReaderCorePanelHost] 为三入口都留了分发分支。
 */
class StatsLedgerEntryRegistrationTest {

    private val expectedRoutes = listOf(
        ReaderCorePanelRoute.TIMER_WEEK_LEDGER,
        ReaderCorePanelRoute.PROGRESS_LEDGER,
        ReaderCorePanelRoute.STAT_REPORT,
    )

    @Test
    fun `three ledger routes are registered panel routes`() {
        val registered = ReaderCorePanelRoute.entries.toSet()
        expectedRoutes.forEach { route ->
            assertTrue("缺少注册路由：${route.id}", registered.contains(route))
            assertNotNull(ReaderCorePanelRoute.byId(route.id))
            assertEquals(route, ReaderCorePanelRoute.byId(route.id))
        }
    }

    @Test
    fun `registered routes carry non blank title summary and keywords`() {
        expectedRoutes.forEach { route ->
            assertTrue(route.title.isNotBlank())
            assertTrue(route.summary.isNotBlank())
            assertTrue(route.keywords.isNotEmpty())
        }
    }

    @Test
    fun `panel host dispatches the three ledger routes`() {
        val host = hostSource()
        expectedRoutes.forEach { route ->
            val branch = "ReaderCorePanelRoute.${route.name} ->"
            assertTrue("面板宿主缺少分发分支：$branch", host.contains(branch))
        }
    }

    private fun hostSource(): String {
        val relative = "io/legado/app/ui/config/readercore/ReaderCorePanelHost.kt"
        val file = listOf(File("src/main/java"), File("app/src/main/java"))
            .first { it.isDirectory }
            .resolve(relative)
        return file.readText()
    }
}
