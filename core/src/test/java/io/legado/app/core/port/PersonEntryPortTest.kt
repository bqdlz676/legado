package io.legado.app.core.port

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [PersonEntryPort] 契约语义单测（FU-264，纯 JVM，零 Android / ui 依赖）。
 *
 * 本端口只有方法签名、无默认实现：下面的 [FakeEntryPort] 仅是接契约的测试缝假实现，
 * 不是生产件。每条断言都必须能失败：不断言恒真、不只断非空。
 *
 * 覆盖口径：① 正常路径（唯一归属进详情并附生卒、歧义走列表全量保留）；② 边界
 * （空白称呼、多人非歧义、三人歧义、生卒无载、无候选）；③ 单位与参数顺序
 * （构造位序、封闭枚举、接口可换、详情唯一候选、生卒可空与非空）。
 */
class PersonEntryPortTest {

    /** 测试缝假件：分支规则复用 [PersonEntryRules]，分组 / 生卒由注入函数给出。 */
    private class FakeEntryPort(
        private val group: (String) -> NameGroupResult,
        private val life: (String) -> LifeSpan?,
    ) : PersonEntryPort {
        override fun enter(name: String): PersonEntryDecision =
            PersonEntryRules.decide(name, group(name), life)
    }

    private fun ref(id: String, name: String) = PersonRef(id = id, name = name, aliases = emptyList())

    private fun group(candidates: List<PersonRef>, ambiguous: Boolean) =
        NameGroupResult(candidates = candidates, ambiguous = ambiguous)

    private val span = LifeSpan(startYear = -362, endYear = -296, basis = listOf("史记"))

    private fun port(
        canned: List<PersonRef> = emptyList(),
        ambiguous: Boolean = false,
        life: LifeSpan? = null,
    ) = FakeEntryPort(
        group = { group(canned, ambiguous) },
        life = { life },
    )

    // ============================== ① 正常路径 ==============================

    @Test
    fun `unique candidate routes to detail`() {
        val subject = port(canned = listOf(ref("p1", "庄周")))
        val decision = subject.enter("庄周")
        assertEquals(EntryRoute.DETAIL, decision.route)
    }

    @Test
    fun `detail decision carries the looked up life span`() {
        val subject = port(canned = listOf(ref("p1", "李耳")), life = span)
        val decision = subject.enter("李耳")
        assertEquals(span, decision.life)
    }

    @Test
    fun `ambiguous group routes to list and keeps all candidates`() {
        val subject = port(
            canned = listOf(ref("p1", "张衡"), ref("p2", "张衡")),
            ambiguous = true,
        )
        val decision = subject.enter("张衡")
        assertEquals(EntryRoute.LIST, decision.route)
        assertEquals(2, decision.candidates.size)
    }

    @Test
    fun `list decision carries no life span`() {
        val subject = port(
            canned = listOf(ref("p1", "甲"), ref("p2", "乙")),
            ambiguous = true,
            life = span,
        )
        val decision = subject.enter("名")
        assertEquals(EntryRoute.LIST, decision.route)
        assertNull(decision.life)
    }

    @Test
    fun `list decision preserves candidate order`() {
        val subject = port(
            canned = listOf(ref("p1", "甲"), ref("p2", "乙"), ref("p3", "丙")),
            ambiguous = true,
        )
        val names = subject.enter("名").candidates.map { it.name }
        assertEquals(listOf("甲", "乙", "丙"), names)
    }

    // ============================== ② 边界 ==============================

    @Test
    fun `blank name yields empty list decision`() {
        val subject = port(canned = listOf(ref("p1", "甲")), ambiguous = true)
        val decision = subject.enter("   ")
        assertEquals(EntryRoute.LIST, decision.route)
        assertTrue(decision.candidates.isEmpty())
        assertNull(decision.life)
    }

    @Test
    fun `two non ambiguous candidates still route to list`() {
        val subject = port(
            canned = listOf(ref("p1", "同名"), ref("p2", "同名")),
            ambiguous = false,
        )
        val decision = subject.enter("同名")
        assertEquals(EntryRoute.LIST, decision.route)
        assertEquals(2, decision.candidates.size)
    }

    @Test
    fun `three way ambiguity keeps all three on the list branch`() {
        val subject = port(
            canned = listOf(ref("p1", "同名"), ref("p2", "同名"), ref("p3", "同名")),
            ambiguous = true,
        )
        val decision = subject.enter("同名")
        assertEquals(EntryRoute.LIST, decision.route)
        assertEquals(3, decision.candidates.size)
    }

    @Test
    fun `unique candidate with missing life still routes to detail`() {
        val subject = port(canned = listOf(ref("p9", "无名")), life = null)
        val decision = subject.enter("无名")
        assertEquals(EntryRoute.DETAIL, decision.route)
        assertNull(decision.life)
    }

    @Test
    fun `empty candidate group yields empty list`() {
        val subject = port(canned = emptyList(), ambiguous = false)
        val decision = subject.enter("不存在")
        assertEquals(EntryRoute.LIST, decision.route)
        assertTrue(decision.candidates.isEmpty())
    }

    // ============================== ③ 单位 / 参数顺序 ==============================

    @Test
    fun `decision constructor order is route candidates life`() {
        val decision = PersonEntryDecision(
            route = EntryRoute.DETAIL,
            candidates = listOf(ref("p1", "孔丘")),
            life = span,
        )
        assertEquals(EntryRoute.DETAIL, decision.route)
        assertEquals("p1", decision.candidates.first().id)
        assertEquals(span, decision.life)
    }

    @Test
    fun `route enum holds exactly list and detail`() {
        val routes = EntryRoute.values().map { it.name }
        assertEquals(listOf("LIST", "DETAIL"), routes)
    }

    @Test
    fun `port is swappable through the interface`() {
        val subject: PersonEntryPort = port(canned = listOf(ref("p1", "庄周")))
        val decision = subject.enter("庄周")
        assertEquals(EntryRoute.DETAIL, decision.route)
    }

    @Test
    fun `detail decision candidates hold the sole reference`() {
        val sole = ref("p7", "孟轲")
        val subject = port(canned = listOf(sole))
        val decision = subject.enter("孟轲")
        assertEquals(1, decision.candidates.size)
        assertEquals(sole, decision.candidates.first())
    }

    @Test
    fun `life span accepts both null and non null`() {
        val missing = PersonEntryDecision(EntryRoute.DETAIL, listOf(ref("p1", "甲")), null)
        val present = PersonEntryDecision(EntryRoute.DETAIL, listOf(ref("p2", "乙")), span)
        assertNull(missing.life)
        assertEquals(span, present.life)
    }
}
