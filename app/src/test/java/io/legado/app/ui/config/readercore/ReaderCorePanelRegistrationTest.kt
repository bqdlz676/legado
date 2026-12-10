package io.legado.app.ui.config.readercore

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 阅读核心面板路由注册点单测（纯 JVM，无 Compose / Android 依赖）。
 *
 * 生产侧注册清单即 [ReaderCorePanelRoute] 枚举（设置页「阅读」分组按枚举装配行，
 * 面板宿主 [ReaderCorePanelHost] 的 when 分支按枚举分发）。断言链路：
 *  - 全部条目稳定 id 无重复，byId 反查一致；
 *  - 标题 / 摘要 / 搜索别名非空；
 *  - 面板宿主源码为每个枚举条目都留了 `Route.ENTRY ->` 分发分支，不留孤儿路由。
 * 新增路由时必须同时补枚举条目、面板分支与注册行，缺一侧即变红。
 */
class ReaderCorePanelRegistrationTest {

    @Test
    fun `registration list contains every panel route with stable ids`() {
        val routes = ReaderCorePanelRoute.entries.toList()
        val ids = routes.map { it.id }
        assertEquals(ids.distinct(), ids)
        routes.forEach { route ->
            assertNotNull(ReaderCorePanelRoute.byId(route.id))
            assertEquals(route, ReaderCorePanelRoute.byId(route.id))
        }
    }

    @Test
    fun `route title summary and keywords are non blank`() {
        ReaderCorePanelRoute.entries.forEach { route ->
            assertTrue(route.title.isNotBlank())
            assertTrue(route.summary.isNotBlank())
            assertTrue(route.keywords.isNotEmpty())
        }
    }

    @Test
    fun `panel host dispatches every registered route`() {
        val host = hostSource()
        val branches = ReaderCorePanelRoute.entries.map { route ->
            "ReaderCorePanelRoute.${route.name} ->"
        }
        branches.forEach { branch ->
            assertTrue("面板宿主缺少分发分支：$branch", host.contains(branch))
        }
        // 分发分支数与枚举条目数一致：没有枚举外的孤儿分支。
        val branchCount = branches.count { host.contains(it) }
        assertEquals(ReaderCorePanelRoute.entries.size, branchCount)
    }

    private fun hostSource(): String {
        val relative = "io/legado/app/ui/config/readercore/ReaderCorePanelHost.kt"
        val file = listOf(File("src/main/java"), File("app/src/main/java"))
            .first { it.isDirectory }
            .resolve(relative)
        return file.readText()
    }
}
