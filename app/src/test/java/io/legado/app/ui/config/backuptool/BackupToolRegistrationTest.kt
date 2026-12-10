package io.legado.app.ui.config.backuptool

import io.legado.app.ui.config.b3.B3BackupToolRow
import io.legado.app.ui.config.b3.b3BackupToolRows
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 备份与导入工具面板注册点单测（纯 JVM，无 Compose / Android 依赖）。
 *
 * 断言链路：设置页「备份与云同步」分组的注册行清单 [b3BackupToolRows] 必须
 *  - 含全部 [BackupToolRoute] 路由，稳定 id 无重复；
 *  - 每行 onClick 触发 openBackupTool 回调，且回传与行内一致的路由；
 *  - 标题 / 摘要 / 搜索别名 / 对账 Host 名非空，路由 byId 反查一致；
 *  - 面板宿主 [BackupToolPanelHost] 的 when 分支与枚举一一对应，测试侧断言
 *    路由集合与已注册行集合相等，新增路由时必须同时补面板分支与注册行。
 */
class BackupToolRegistrationTest {

    @Test
    fun `registration list contains every tool route with stable ids`() {
        val rows = b3BackupToolRows {}
        val routes = rows.map { (it as B3BackupToolRow).route }
        assertEquals(BackupToolRoute.entries.size, rows.size)
        assertEquals(BackupToolRoute.entries.toSet(), routes.toSet())
        val ids = routes.map { it.id }
        assertEquals(ids.distinct(), ids)
        routes.forEach { route ->
            assertNotNull(BackupToolRoute.byId(route.id))
            assertEquals(route, BackupToolRoute.byId(route.id))
        }
    }

    @Test
    fun `row click forwards matching route to openBackupTool`() {
        val opened = mutableListOf<BackupToolRoute>()
        val rows = b3BackupToolRows { route -> opened.add(route) }
        rows.forEach { row -> (row as B3BackupToolRow).onClick() }
        assertEquals(BackupToolRoute.entries.toSet(), opened.toSet())
        rows.forEach { row ->
            val toolRow = row as B3BackupToolRow
            assertEquals(toolRow.route, opened.first { it == toolRow.route })
        }
    }

    @Test
    fun `row title summary keywords and host are non blank`() {
        val rows = b3BackupToolRows {}
        rows.forEach { row ->
            val toolRow = row as B3BackupToolRow
            assertTrue(toolRow.title.isNotBlank())
            assertTrue(toolRow.summary?.isNotBlank() == true)
            assertTrue(toolRow.keywords.isNotEmpty())
            assertTrue(toolRow.route.host.isNotBlank())
        }
    }

    @Test
    fun `route ids match panel host dispatch coverage`() {
        val expected = BackupToolRoute.entries.map { it.id }.sorted()
        val registered = b3BackupToolRows {}.map { (it as B3BackupToolRow).route.id }.sorted()
        assertEquals(expected, registered)
    }

    @Test
    fun `each route maps to the documented core host`() {
        val expectedHosts = mapOf(
            BackupToolRoute.SELECTOR to "BackupselectHost",
            BackupToolRoute.EXPORT_RANGE to "ExportrangeHost",
            BackupToolRoute.IMPORT_QUEUE to "ImportQueueHost",
        )
        BackupToolRoute.entries.forEach { route ->
            assertEquals(expectedHosts[route], route.host)
        }
    }
}
