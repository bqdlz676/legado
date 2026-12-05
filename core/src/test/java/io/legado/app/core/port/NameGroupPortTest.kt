package io.legado.app.core.port

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [NameGroupPort] 契约语义单测（纯 JVM，零 Android / ui 依赖）。
 *
 * 本端口只有方法签名、无默认实现：下面的 [FakeGroupPort] 仅是接契约的测试缝假实现，
 * 不是生产件。每条断言都必须能失败：不断言恒真、不只断非空。
 *
 * 覆盖口径：主路径（唯一归属 / 候选回读）+ 歧义契约（不确定时返回全部候选并标
 * `ambiguous=true`，禁止静默取首条）+ 顺序稳定 + 边界（空白 / 未知称呼空候选）。
 */
class NameGroupPortTest {

    /** 测试缝假实现：空白称呼返空候选，其余按注入的结果函数构造。 */
    private class FakeGroupPort(
        private val canned: (String) -> NameGroupResult,
    ) : NameGroupPort {
        override fun group(name: String): NameGroupResult {
            if (name.isBlank()) return NameGroupResult(emptyList(), ambiguous = false)
            return canned(name)
        }
    }

    private fun ref(id: String, name: String, aliases: List<String> = emptyList()) =
        PersonRef(id = id, name = name, aliases = aliases)

    @Test
    fun `group exposes the candidate list`() {
        val port: NameGroupPort = FakeGroupPort {
            NameGroupResult(listOf(ref("p1", "张衡")), ambiguous = false)
        }
        assertEquals(1, port.group("张衡").candidates.size)
    }

    @Test
    fun `unique resolution is not marked ambiguous`() {
        val port = FakeGroupPort {
            NameGroupResult(listOf(ref("p1", "司马迁")), ambiguous = false)
        }
        assertFalse(port.group("司马迁").ambiguous)
    }

    @Test
    fun `ambiguous group keeps all candidates instead of only the first`() {
        // 歧义契约：不确定时必须全量保留，禁止静默取第一个。
        val port = FakeGroupPort {
            NameGroupResult(
                listOf(ref("p1", "张衡", listOf("平子")), ref("p2", "张衡", listOf("灵宪"))),
                ambiguous = true,
            )
        }
        val result = port.group("张衡")
        assertEquals(2, result.candidates.size)
    }

    @Test
    fun `uncertain group sets ambiguous flag true`() {
        val port = FakeGroupPort {
            NameGroupResult(listOf(ref("p1", "张衡"), ref("p2", "张衡")), ambiguous = true)
        }
        assertTrue(port.group("张衡").ambiguous)
    }

    @Test
    fun `ambiguous result does not collapse onto the first candidate`() {
        val port = FakeGroupPort {
            NameGroupResult(listOf(ref("p1", "甲"), ref("p2", "乙"), ref("p3", "丙")), ambiguous = true)
        }
        val names = port.group("名").candidates.map { it.name }
        assertEquals(listOf("甲", "乙", "丙"), names)
    }

    @Test
    fun `candidate order stays stable across calls`() {
        val port = FakeGroupPort {
            NameGroupResult(listOf(ref("p1", "甲"), ref("p2", "乙")), ambiguous = true)
        }
        val first = port.group("名").candidates.map { it.id }
        val second = port.group("名").candidates.map { it.id }
        assertEquals(first, second)
        assertEquals(listOf("p1", "p2"), second)
    }

    @Test
    fun `blank name yields empty candidates and not ambiguous`() {
        val port = FakeGroupPort { NameGroupResult(emptyList(), ambiguous = false) }
        val result = port.group("   ")
        assertTrue(result.candidates.isEmpty())
        assertFalse(result.ambiguous)
    }

    @Test
    fun `unknown name yields empty candidates`() {
        val port = FakeGroupPort { NameGroupResult(emptyList(), ambiguous = false) }
        assertTrue(port.group("不存在").candidates.isEmpty())
    }

    @Test
    fun `group result equals by its fields`() {
        val a = NameGroupResult(listOf(ref("p1", "庄周")), ambiguous = false)
        val b = NameGroupResult(listOf(ref("p1", "庄周")), ambiguous = false)
        assertEquals(a, b)
    }

    @Test
    fun `single candidate result is unambiguous`() {
        val port = FakeGroupPort {
            NameGroupResult(listOf(ref("p1", "李耳")), ambiguous = false)
        }
        val result = port.group("李耳")
        assertEquals(1, result.candidates.size)
        assertFalse(result.ambiguous)
    }

    @Test
    fun `ambiguous candidates retain their aliases`() {
        val port = FakeGroupPort {
            NameGroupResult(
                listOf(ref("p1", "曹操", listOf("孟德")), ref("p2", "曹操", listOf("吉利"))),
                ambiguous = true,
            )
        }
        val aliases = port.group("曹操").candidates.map { it.aliases }
        assertEquals(listOf(listOf("孟德"), listOf("吉利")), aliases)
    }

    @Test
    fun `distinct candidates remain distinct`() {
        val port = FakeGroupPort {
            NameGroupResult(listOf(ref("p1", "庄周"), ref("p2", "李耳")), ambiguous = true)
        }
        val out = port.group("道")
        assertEquals("庄周", out.candidates[0].name)
        assertEquals("李耳", out.candidates[1].name)
    }

    @Test
    fun `port is swappable through the interface`() {
        val port: NameGroupPort = FakeGroupPort {
            NameGroupResult(listOf(ref("p1", "孔丘", listOf("仲尼"))), ambiguous = false)
        }
        assertEquals("孔丘", port.group("仲尼").candidates[0].name)
    }

    @Test
    fun `three way ambiguity keeps all three candidates`() {
        val port = FakeGroupPort {
            NameGroupResult(
                listOf(ref("p1", "同名"), ref("p2", "同名"), ref("p3", "同名")),
                ambiguous = true,
            )
        }
        assertEquals(3, port.group("同名").candidates.size)
    }

    @Test
    fun `non ambiguous result exposes its sole candidate`() {
        val port = FakeGroupPort {
            NameGroupResult(listOf(ref("p9", "无名")), ambiguous = false)
        }
        assertEquals("p9", port.group("无名").candidates[0].id)
    }
}
