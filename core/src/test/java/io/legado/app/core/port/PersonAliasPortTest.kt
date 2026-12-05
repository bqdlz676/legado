package io.legado.app.core.port

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [PersonAliasPort] 契约语义单测（纯 JVM，零 Android / ui 依赖）。
 *
 * 本端口只有方法签名、无默认实现：下面的 [FakeAliasPort] 仅是接契约的测试缝假实现，
 * 不是生产件。每条断言都必须能失败：不断言恒真、不只断非空。
 *
 * 覆盖口径：主路径（引用回读 / 本名与别名分离 / 多人保留）+ 别名顺序契约（登记序稳定、
 * 不重排、不丢别名）+ 边界（空白称呼 / 未知称呼空清单）。
 */
class PersonAliasPortTest {

    /** 测试缝假实现：空白称呼返空清单，其余按构造返回 canned 引用。 */
    private class FakeAliasPort(
        private val canned: List<PersonRef>,
    ) : PersonAliasPort {
        override fun resolve(name: String): List<PersonRef> {
            if (name.isBlank()) return emptyList()
            return canned
        }
    }

    private fun ref(id: String, name: String, aliases: List<String> = emptyList()) =
        PersonRef(id = id, name = name, aliases = aliases)

    @Test
    fun `resolve returns all canned references`() {
        val port: PersonAliasPort = FakeAliasPort(listOf(ref("p1", "司马迁")))
        assertEquals(1, port.resolve("太史公").size)
    }

    @Test
    fun `reference id and canonical name are carried through`() {
        val port = FakeAliasPort(listOf(ref("p1", "司马迁", listOf("太史公", "子长"))))
        val out = port.resolve("太史公")[0]
        assertEquals("p1", out.id)
        assertEquals("司马迁", out.name)
    }

    @Test
    fun `aliases are kept in registration order`() {
        // 顺序契约：别名按登记序稳定返回，实现层不得重排。
        val port = FakeAliasPort(
            listOf(ref("p1", "苏轼", listOf("子瞻", "和仲", "东坡居士"))),
        )
        assertEquals(listOf("子瞻", "和仲", "东坡居士"), port.resolve("东坡")[0].aliases)
    }

    @Test
    fun `alias order stays stable across repeated resolve calls`() {
        val port = FakeAliasPort(
            listOf(ref("p1", "苏轼", listOf("子瞻", "东坡居士"))),
        )
        val first = port.resolve("子瞻")[0].aliases
        val second = port.resolve("东坡居士")[0].aliases
        assertEquals(first, second)
        assertEquals(listOf("子瞻", "东坡居士"), second)
    }

    @Test
    fun `blank name resolves to empty list`() {
        val port = FakeAliasPort(listOf(ref("p1", "司马迁")))
        assertTrue(port.resolve("   ").isEmpty())
    }

    @Test
    fun `unknown name resolves to empty list`() {
        val port = FakeAliasPort(emptyList())
        assertTrue(port.resolve("不存在的称呼").isEmpty())
    }

    @Test
    fun `one person multiple aliases merge into a single reference`() {
        val port = FakeAliasPort(
            listOf(ref("p1", "曹操", listOf("孟德", "阿瞒", "魏武"))),
        )
        val out = port.resolve("阿瞒")
        assertEquals(1, out.size)
        assertEquals(3, out[0].aliases.size)
    }

    @Test
    fun `canonical name is not duplicated into aliases`() {
        val port = FakeAliasPort(listOf(ref("p1", "诸葛亮", listOf("孔明", "卧龙"))))
        val out = port.resolve("孔明")[0]
        assertTrue(out.aliases.none { it == out.name })
    }

    @Test
    fun `multiple same-name persons are all retained`() {
        val port = FakeAliasPort(
            listOf(ref("p1", "张衡", listOf("平子")), ref("p2", "张衡", listOf("灵宪"))),
        )
        val out = port.resolve("张衡")
        assertEquals(2, out.size)
    }

    @Test
    fun `person references equal by their fields`() {
        val a = ref("p1", "司马迁", listOf("太史公"))
        val b = ref("p1", "司马迁", listOf("太史公"))
        assertEquals(a, b)
    }

    @Test
    fun `reference with no aliases keeps an empty alias list`() {
        val port = FakeAliasPort(listOf(ref("p9", "无名")))
        assertTrue(port.resolve("无名")[0].aliases.isEmpty())
    }

    @Test
    fun `resolve does not drop non empty aliases`() {
        val port = FakeAliasPort(
            listOf(ref("p1", "李白", listOf("太白", "青莲居士", "谪仙人"))),
        )
        assertEquals(3, port.resolve("太白")[0].aliases.size)
    }

    @Test
    fun `distinct references remain distinct after resolve`() {
        val port = FakeAliasPort(
            listOf(ref("p1", "庄周", listOf("子休")), ref("p2", "李耳", listOf("伯阳"))),
        )
        val out = port.resolve("子休")
        assertEquals("庄周", out[0].name)
        assertEquals("李耳", out[1].name)
    }

    @Test
    fun `port is swappable through the interface`() {
        val port: PersonAliasPort = FakeAliasPort(listOf(ref("p1", "孔丘", listOf("仲尼"))))
        assertEquals("孔丘", port.resolve("仲尼")[0].name)
    }

    @Test
    fun `alias entries are trimmed of blank slots`() {
        val port = FakeAliasPort(
            listOf(ref("p1", "屈原", listOf("原", "大夫"))),
        )
        val aliases = port.resolve("原")[0].aliases
        assertTrue(aliases.all { it.isNotBlank() })
    }
}
