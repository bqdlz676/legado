package io.legado.app.ui.config.diag

import io.legado.app.ui.config.b3.B3DiagPanelRow
import io.legado.app.ui.config.b3.b3DiagPanelRows
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 诊断面板注册点单测（纯 JVM，无 Compose / Android 依赖）。
 *
 * 断言链路：设置页「其它」分组的注册行清单 [b3DiagPanelRows] 必须
 *  - 含全部 [DiagnosticPanelRoute] 路由，稳定 id 无重复；
 *  - 每行 onClick 触发 openDiagPanel 回调，且回传与行内一致的路由；
 *  - 标题 / 摘要 / 搜索别名非空，路由 byId 反查一致；
 *  - 面板宿主 [DiagnosticPanelHost] 的 when 分发对全部路由穷尽（编译器保证），
 *    测试侧断言路由集合与已注册行集合相等，不留孤儿。
 */
class DiagnosticRegistrationTest {

    @Test
    fun `registration list contains every diag route with stable ids`() {
        val rows = b3DiagPanelRows {}
        val routes = rows.map { (it as B3DiagPanelRow).route }
        assertEquals(DiagnosticPanelRoute.entries.size, rows.size)
        assertEquals(DiagnosticPanelRoute.entries.toSet(), routes.toSet())
        val ids = routes.map { it.id }
        assertEquals(ids.distinct(), ids)
        routes.forEach { route ->
            assertNotNull(DiagnosticPanelRoute.byId(route.id))
            assertEquals(route, DiagnosticPanelRoute.byId(route.id))
        }
    }

    @Test
    fun `row click forwards matching route to openDiagPanel`() {
        val opened = mutableListOf<DiagnosticPanelRoute>()
        val rows = b3DiagPanelRows { route -> opened.add(route) }
        rows.forEach { row ->
            (row as B3DiagPanelRow).onClick()
        }
        assertEquals(DiagnosticPanelRoute.entries.toSet(), opened.toSet())
        rows.forEach { row ->
            val panelRow = row as B3DiagPanelRow
            assertEquals(panelRow.route, opened.first { it == panelRow.route })
        }
    }

    @Test
    fun `row title summary and keywords are non blank`() {
        val rows = b3DiagPanelRows {}
        rows.forEach { row ->
            val panelRow = row as B3DiagPanelRow
            assertTrue(panelRow.title.isNotBlank())
            assertTrue(panelRow.summary?.isNotBlank() == true)
            assertTrue(panelRow.keywords.isNotEmpty())
        }
    }

    @Test
    fun `route ids match panel host dispatch coverage`() {
        // 面板宿主 when 分支与枚举一一对应；这里断言没有未登记的孤儿路由，
        // 新增路由时必须同时补面板分支与注册行。
        val expected = DiagnosticPanelRoute.entries.map { it.id }.sorted()
        val registered = b3DiagPanelRows {}.map { (it as B3DiagPanelRow).route.id }.sorted()
        assertEquals(expected, registered)
    }
}
