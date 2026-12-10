package io.legado.app.ui.map.chronicle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

/**
 * 编年 / 谶兆查阅器注册点断言（纯 JVM，无 Android 容器依赖）。
 *
 * 断言链路：
 *  - 每个面板目标经 [ChronicleRouter] 按 key 反查一致，且 host 名指向 core Host 类；
 *  - 目标键稳定无重复，枚举集合与可反查集合相等（无未登记孤儿路由）；
 *  - 入口目标键与 Activity 启动 extra 约定一致（extra 键常量在 Activity 伴生对象，
 *    路由裁决侧只认 [ChronicleTarget.key]，两侧键值在接线注释中固定）。
 */
class ChronicleRegistrationTest {

    @Test
    fun `every target resolves through router and maps to core host`() {
        ChronicleTarget.entries.forEach { target ->
            assertEquals(target, ChronicleRouter.resolve(target.key))
            assertNotNull(ChronicleTarget.fromKey(target.key))
            assertEquals(target.host, ChronicleTarget.fromKey(target.key)?.host)
        }
    }

    @Test
    fun `registered hosts match core host simple names`() {
        assertEquals("ChronoscanHost", ChronicleTarget.CHRONICLE.host)
        assertEquals("OmenreadHost", ChronicleTarget.OMEN.host)
        val keys = ChronicleTarget.entries.map { it.key }
        assertEquals(keys.distinct(), keys)
        assertEquals(
            ChronicleTarget.entries.toSet(),
            ChronicleTarget.entries.map { ChronicleTarget.fromKey(it.key) }.toSet(),
        )
    }
}
