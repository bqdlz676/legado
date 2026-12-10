package io.legado.app.ui.config.readercore

import io.legado.app.ui.config.b3.B3PanelRow
import io.legado.app.ui.config.b3.b3ReaderCorePanelRows
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 统计与台账域三入口注册点单测（纯 JVM，无 Compose / Android 依赖）。
 *
 * 断言链路：设置页「阅读」分组注册行清单 [b3ReaderCorePanelRows] 必须为三个入口
 * 各生成一行，行内路由与枚举一致；点击 onClick 上交与行内相同的路由，面板宿主
 * [ReaderCorePanelHost] 按该路由分发到对应面板（when 分支与枚举一一对应）。
 */
class StatsLedgerEntryRegistrationTest {

    private val expectedRoutes = listOf(
        ReaderCorePanelRoute.TIMER_WEEK_LEDGER,
        ReaderCorePanelRoute.PROGRESS_LEDGER,
        ReaderCorePanelRoute.STAT_REPORT,
    )

    @Test
    fun `three ledger routes are registered in panel row list`() {
        val rows = b3ReaderCorePanelRows {}
        val registered = rows.map { (it as B3PanelRow).route }
        expectedRoutes.forEach { route ->
            assertTrue("缺少注册路由：${route.id}", registered.contains(route))
            assertNotNull(ReaderCorePanelRoute.byId(route.id))
            assertEquals(route, ReaderCorePanelRoute.byId(route.id))
        }
    }

    @Test
    fun `registered rows carry non blank title summary and keywords`() {
        val rows = b3ReaderCorePanelRows {}
        expectedRoutes.forEach { route ->
            val panelRow = rows
                .filterIsInstance<B3PanelRow>()
                .first { it.route == route }
            assertTrue(panelRow.title.isNotBlank())
            assertTrue(panelRow.summary?.isNotBlank() == true)
            assertTrue(panelRow.keywords.isNotEmpty())
        }
    }

    @Test
    fun `row click forwards the matching route to openPanel`() {
        val opened = mutableListOf<ReaderCorePanelRoute>()
        val rows = b3ReaderCorePanelRows { route -> opened.add(route) }
        expectedRoutes.forEach { route ->
            val panelRow = rows
                .filterIsInstance<B3PanelRow>()
                .first { it.route == route }
            panelRow.onClick()
        }
        assertEquals(expectedRoutes.toSet(), opened.toSet())
    }
}
