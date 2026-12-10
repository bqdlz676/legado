package io.legado.app.ui.config.readercore

import io.legado.app.ui.config.b3.B3PanelRow
import io.legado.app.ui.config.b3.b3ReaderCorePanelRows
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅读核心面板注册点单测（纯 JVM，无 Compose / Android 依赖）。
 *
 * 断言链路：设置页「阅读」分组的注册行清单 [b3ReaderCorePanelRows] 必须
 *  - 含全部 [ReaderCorePanelRoute] 路由，稳定 id 无重复；
 *  - 每行 onClick 触发 openPanel 回调，且回传与行内一致的路由；
 *  - 标题 / 摘要 / 搜索别名非空，路由 byId 反查一致；
 *  - 面板宿主 [ReaderCorePanelHost] 的 when 分发对全部路由穷尽（编译器保证），
 *    测试侧断言路由集合与已注册行集合相等。
 */
class ReaderCorePanelRegistrationTest {

    @Test
    fun `registration list contains every panel route with stable ids`() {
        val rows = b3ReaderCorePanelRows {}
        val routes = rows.map { (it as B3PanelRow).route }
        assertEquals(ReaderCorePanelRoute.entries.size, rows.size)
        assertEquals(ReaderCorePanelRoute.entries.toSet(), routes.toSet())
        val ids = routes.map { it.id }
        assertEquals(ids.distinct(), ids)
        routes.forEach { route ->
            assertNotNull(ReaderCorePanelRoute.byId(route.id))
            assertEquals(route, ReaderCorePanelRoute.byId(route.id))
        }
    }

    @Test
    fun `row click forwards matching route to openPanel`() {
        val opened = mutableListOf<ReaderCorePanelRoute>()
        val rows = b3ReaderCorePanelRows { route -> opened.add(route) }
        rows.forEach { row ->
            (row as B3PanelRow).onClick()
        }
        assertEquals(ReaderCorePanelRoute.entries.toSet(), opened.toSet())
        rows.forEach { row ->
            val panelRow = row as B3PanelRow
            assertEquals(panelRow.route, opened.first { it == panelRow.route })
        }
    }

    @Test
    fun `row title summary and keywords are non blank`() {
        val rows = b3ReaderCorePanelRows {}
        rows.forEach { row ->
            val panelRow = row as B3PanelRow
            assertTrue(panelRow.title.isNotBlank())
            assertTrue(panelRow.summary?.isNotBlank() == true)
            assertTrue(panelRow.keywords.isNotEmpty())
        }
    }

    @Test
    fun `route ids match panel host dispatch coverage`() {
        // 面板宿主 when 分支与枚举一一对应；这里断言没有未登记的孤儿路由，
        // 新增路由时必须同时补面板分支与注册行。
        val expected = ReaderCorePanelRoute.entries.map { it.id }.sorted()
        val registered = b3ReaderCorePanelRows {}.map { (it as B3PanelRow).route.id }.sorted()
        assertEquals(expected, registered)
    }
}
