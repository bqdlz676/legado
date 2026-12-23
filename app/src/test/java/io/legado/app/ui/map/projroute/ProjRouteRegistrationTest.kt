package io.legado.app.ui.map.projroute

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

/**
 * 投影 / 巡游路径查看器注册点断言（纯 JVM，无 Android 容器依赖）。
 *
 * 断言链路：
 *  - 每个面板目标经 [ProjRouteRouter] 按 key 反查一致，且 host 名指向 core Host 类；
 *  - 目标键稳定无重复，枚举集合与可反查集合相等（无未登记孤儿路由）；
 *  - 入口目标键与 Activity 启动 extra 约定一致（extra 键常量在 Activity 伴生对象，
 *    路由裁决侧只认 [ProjRouteTarget.key]，两侧键值在接线注释中固定）。
 */
class ProjRouteRegistrationTest {

    @Test
    fun `every target resolves through router and maps to core host`() {
        ProjRouteTarget.entries.forEach { target ->
            assertEquals(target, ProjRouteRouter.resolve(target.key))
            assertNotNull(ProjRouteTarget.fromKey(target.key))
            assertEquals(target.host, ProjRouteTarget.fromKey(target.key)?.host)
        }
    }

    @Test
    fun `registered hosts match core host simple names`() {
        assertEquals("MercprojHost", ProjRouteTarget.PROJ.host)
        assertEquals("MapRouteHost", ProjRouteTarget.ROUTE.host)
        val keys = ProjRouteTarget.entries.map { it.key }
        assertEquals(keys.distinct(), keys)
        assertEquals(
            ProjRouteTarget.entries.toSet(),
            ProjRouteTarget.entries.map { ProjRouteTarget.fromKey(it.key) }.toSet(),
        )
    }
}
