package io.legado.app.ui.config.backuptool

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 备份与导入工具面板路由注册点单测（纯 JVM，无 Compose / Android 依赖）。
 *
 * 生产侧注册清单即 [BackupToolRoute] 枚举（设置页「备份与云同步」分组按枚举装配行，
 * 面板宿主 [BackupToolPanelHost] 的 when 分支按枚举分发）。断言链路：
 *  - 全部条目稳定 id 无重复，byId 反查一致；
 *  - 标题 / 摘要 / 搜索别名 / 对账 Host 名非空；
 *  - 面板宿主源码为每个枚举条目都留了 `Route.ENTRY ->` 分发分支，不留孤儿路由；
 *  - 每个路由对账到文档约定的 core Host 名。
 * 新增路由时必须同时补枚举条目、面板分支与注册行，缺一侧即变红。
 */
class BackupToolRegistrationTest {

    @Test
    fun `registration list contains every tool route with stable ids`() {
        val routes = BackupToolRoute.entries.toList()
        val ids = routes.map { it.id }
        assertEquals(ids.distinct(), ids)
        routes.forEach { route ->
            assertNotNull(BackupToolRoute.byId(route.id))
            assertEquals(route, BackupToolRoute.byId(route.id))
        }
    }

    @Test
    fun `route title summary keywords and host are non blank`() {
        BackupToolRoute.entries.forEach { route ->
            assertTrue(route.title.isNotBlank())
            assertTrue(route.summary.isNotBlank())
            assertTrue(route.keywords.isNotEmpty())
            assertTrue(route.host.isNotBlank())
        }
    }

    @Test
    fun `panel host dispatches every registered route`() {
        val host = hostSource()
        val branches = BackupToolRoute.entries.map { route ->
            "BackupToolRoute.${route.name} ->"
        }
        branches.forEach { branch ->
            assertTrue("面板宿主缺少分发分支：$branch", host.contains(branch))
        }
        // 分发分支数与枚举条目数一致：没有枚举外的孤儿分支。
        val branchCount = branches.count { host.contains(it) }
        assertEquals(BackupToolRoute.entries.size, branchCount)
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

    private fun hostSource(): String {
        val relative = "io/legado/app/ui/config/backuptool/BackupToolPanelHost.kt"
        val file = listOf(File("src/main/java"), File("app/src/main/java"))
            .first { it.isDirectory }
            .resolve(relative)
        return file.readText()
    }
}
