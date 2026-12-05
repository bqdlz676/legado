package io.legado.app.core.port

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [EntityEntryPort] 契约语义单测（FU-266，纯 JVM，零 Android / ui 依赖）。
 *
 * 本端口只有方法签名、无默认实现：下面的 [FakeEntryPort] 仅是接契约的测试缝假实现，
 * 不是生产件。每条断言都必须能失败：不断言恒真、不只断非空。
 *
 * 覆盖口径：① 正常路径（摘要回读、命中不缺释义、入口可点、称呼原样回传、接口可换）；
 * ② 边界（无释义标缺、缺释义仍可点、空白称呼缺释义、空白仍可点、无释义摘要字段为空）；
 * ③ 单位与参数顺序（DTO 构造位序、摘要位序、规则命中 / 缺释义两侧 clickable 恒真、
 *   缺释义标记与摘要空值一致）。
 */
class EntityEntryPortTest {

    /** 测试缝假件：分支规则复用 [EntityEntryRules]，查询摘要由注入函数给出。 */
    private class FakeEntryPort(
        private val lookup: (String) -> EntitySummary?,
    ) : EntityEntryPort {
        override fun enter(name: String): EntityEntryDecision =
            EntityEntryRules.decide(name, lookup(name))
    }

    private fun summary(name: String = "九鼎", note: String = "古代礼器") =
        EntitySummary(name = name, summary = note)

    // ============================== ① 正常路径 ==============================

    @Test
    fun `entered summary is carried back in decision`() {
        val port: EntityEntryPort = FakeEntryPort { summary() }
        assertEquals("九鼎", port.enter("九鼎").definition?.name)
    }

    @Test
    fun `hit entry is not marked missing`() {
        val port = FakeEntryPort { summary() }
        assertFalse(port.enter("九鼎").missingDefinition)
    }

    @Test
    fun `hit entry stays clickable`() {
        val port = FakeEntryPort { summary() }
        assertTrue(port.enter("九鼎").clickable)
    }

    @Test
    fun `name is echoed unchanged`() {
        val port = FakeEntryPort { summary(name = "轩辕剑") }
        assertEquals("轩辕剑", port.enter("轩辕剑").name)
    }

    @Test
    fun `port is swappable through the interface`() {
        val port: EntityEntryPort = FakeEntryPort { null }
        assertNull(port.enter("无名").definition)
    }

    // ============================== ② 边界 ==============================

    @Test
    fun `null summary marks missing definition`() {
        val port = FakeEntryPort { null }
        assertTrue(port.enter("青囊").missingDefinition)
    }

    @Test
    fun `missing definition entry remains clickable`() {
        // 关键契约：无释义入口仍可点，禁止在缺释义时禁用入口。
        val port = FakeEntryPort { null }
        assertTrue(port.enter("青囊").clickable)
    }

    @Test
    fun `blank name marks missing definition`() {
        val port = FakeEntryPort { summary() }
        assertTrue(port.enter("   ").missingDefinition)
    }

    @Test
    fun `blank name entry still clickable`() {
        val port = FakeEntryPort { summary() }
        assertTrue(port.enter("   ").clickable)
    }

    @Test
    fun `null summary definition field is null`() {
        val port = FakeEntryPort { null }
        assertNull(port.enter("青囊").definition)
    }

    // ============================== ③ 单位与参数顺序 ==============================

    @Test
    fun `decision field order matches dto declaration`() {
        // 参数顺序契约：按 DTO 声明位序 (name, definition, missingDefinition, clickable) 构造回读。
        val summary = summary("鼎", "礼器")
        val decision = EntityEntryDecision("鼎", summary, false, true)
        assertEquals("鼎", decision.name)
        assertEquals(summary, decision.definition)
        assertFalse(decision.missingDefinition)
        assertTrue(decision.clickable)
    }

    @Test
    fun `summary name and note map in order`() {
        val s = summary("节杖", "使者所持")
        assertEquals("节杖", s.name)
        assertEquals("使者所持", s.summary)
    }

    @Test
    fun `rules decide keeps clickable true on hit`() {
        val decision = EntityEntryRules.decide("九鼎", summary())
        assertTrue(decision.clickable)
    }

    @Test
    fun `rules decide keeps clickable true on miss`() {
        val decision = EntityEntryRules.decide("无名", null)
        assertTrue(decision.clickable)
    }

    @Test
    fun `missing flag agrees with summary null`() {
        val hit = EntityEntryRules.decide("鼎", summary())
        val miss = EntityEntryRules.decide("鼎", null)
        assertFalse(hit.missingDefinition)
        assertTrue(miss.missingDefinition)
    }
}
