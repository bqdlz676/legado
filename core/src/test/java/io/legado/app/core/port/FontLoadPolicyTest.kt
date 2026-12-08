package io.legado.app.core.port

import io.legado.app.core.port.FontLoadOutcome
import io.legado.app.core.port.FontLoadPolicy
import io.legado.app.core.port.FontSourcePort
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * [FontLoadPolicy] 纯函数单测：预算红线三态（等于上限 / 超一点 / 远低上限 / 空预算）与
 * 加载判型四路径（体积不可读 / 超体积 / 字节不可读 / 构造失败 / 成功）。零 android import，
 * 纯 JVM 跑通。期望值由契约口径推出：老实现 `size > budget` 才拒、等于上限通过；
 * 评估顺序为 体积 → 预算 → 字节 → 构造缝。
 */
class FontLoadPolicyTest {

    /** 内存假来源：体积表 / 字节表按标识查表，读不到返回 null，镜像端口「不抛异常」口径。 */
    private class FakeFontSource(
        private val sizes: Map<String, Long?>,
        private val payloads: Map<String, ByteArray?>,
    ) : FontSourcePort {

        override fun listAvailable(): List<String> = sizes.keys.toList()

        override fun isAvailable(identity: String): Boolean = identity in sizes

        override fun sizeOf(identity: String): Long? = sizes[identity]

        override fun bytesOf(identity: String): ByteArray? = payloads[identity]
    }

    @Test
    fun `judgeBudget accepts size exactly equal to budget`() {
        // 契约：老实现仅 `size > budget` 拒，等于上限不拒 → WithinBudget。
        val verdict = FontLoadPolicy.judgeBudget(bytes = 204800, budgetBytes = 204800)
        assertEquals(true, verdict is FontLoadPolicy.BudgetVerdict.WithinBudget)
    }

    @Test
    fun `judgeBudget rejects size one byte above budget`() {
        // 契约：超上限一点即超限拒绝，分型须带回实际体积与预算两条值。
        val verdict = FontLoadPolicy.judgeBudget(bytes = 204801, budgetBytes = 204800)
        assertEquals(true, verdict is FontLoadPolicy.BudgetVerdict.ExceedsBudget)
        val rejected = verdict as FontLoadPolicy.BudgetVerdict.ExceedsBudget
        assertEquals(204801, rejected.bytes)
        assertEquals(204800, rejected.budgetBytes)
    }

    @Test
    fun `judgeBudget accepts size far below budget`() {
        // 契约：远低上限 → WithinBudget。
        val verdict = FontLoadPolicy.judgeBudget(bytes = 1024, budgetBytes = 204800)
        assertEquals(true, verdict is FontLoadPolicy.BudgetVerdict.WithinBudget)
    }

    @Test
    fun `judgeBudget passes through null budget with no red line`() {
        // 契约：老 `maxSubsetBytes?.let` 空预算跳过分支，不配置红线即不校验，再大也通过。
        val verdict = FontLoadPolicy.judgeBudget(bytes = Long.MAX_VALUE, budgetBytes = null)
        assertEquals(true, verdict is FontLoadPolicy.BudgetVerdict.WithinBudget)
    }

    @Test
    fun `evaluate size unreadable classifies SizeUnreadable`() {
        // 老首条 LoadFailed：体积读不出 → SizeUnreadable；字节缝不再被调用。
        val source = FakeFontSource(sizes = mapOf("Body.otf" to null), payloads = emptyMap())
        val outcome = FontLoadPolicy.evaluate(
            identity = "Body.otf",
            source = source,
            budgetBytes = 204800,
            constructHandle = { error("构造缝不应被调用") },
        )
        assertEquals(true, outcome is FontLoadOutcome.LoadFailed.SizeUnreadable)
        assertEquals("Body.otf", outcome.identity)
    }

    @Test
    fun `evaluate bytes unreadable classifies BytesUnreadable`() {
        // 老第二条 LoadFailed：体积可读、字节读不出 → BytesUnreadable；构造缝不再被调用。
        val source = FakeFontSource(
            sizes = mapOf("Body.otf" to 1024L),
            payloads = mapOf("Body.otf" to null),
        )
        val outcome = FontLoadPolicy.evaluate(
            identity = "Body.otf",
            source = source,
            budgetBytes = 204800,
            constructHandle = { error("构造缝不应被调用") },
        )
        assertEquals(true, outcome is FontLoadOutcome.LoadFailed.BytesUnreadable)
        assertEquals("Body.otf", outcome.identity)
    }

    @Test
    fun `evaluate constructor returning null classifies HandleConstructionFailed`() {
        // 老第三条 LoadFailed：字节可读但构造缝返回空 → HandleConstructionFailed。
        val source = FakeFontSource(
            sizes = mapOf("Body.otf" to 1024L),
            payloads = mapOf("Body.otf" to ByteArray(4)),
        )
        val outcome = FontLoadPolicy.evaluate(
            identity = "Body.otf",
            source = source,
            budgetBytes = 204800,
            constructHandle = { null },
        )
        assertEquals(true, outcome is FontLoadOutcome.LoadFailed.HandleConstructionFailed)
        assertEquals("Body.otf", outcome.identity)
    }

    @Test
    fun `evaluate happy path returns Ready carrying bytes and handle`() {
        // 全链路通过：体积在红线内、字节可读、构造缝产出句柄 → Ready。
        val source = FakeFontSource(
            sizes = mapOf("Body.otf" to 1024L),
            payloads = mapOf("Body.otf" to ByteArray(4)),
        )
        val outcome = FontLoadPolicy.evaluate(
            identity = "Body.otf",
            source = source,
            budgetBytes = 204800,
            constructHandle = { "fake-handle" },
        )
        assertEquals(true, outcome is FontLoadOutcome.Ready)
        val ready = outcome as FontLoadOutcome.Ready
        assertEquals("Body.otf", ready.identity)
        assertEquals(1024L, ready.bytes)
        assertEquals("fake-handle", ready.handle)
    }

    @Test
    fun `evaluate oversize classifies RejectedOversize before reading bytes`() {
        // 超体积分支先于取字节：字节表给 null 也不得走到 BytesUnreadable；分型带回体积与预算。
        val source = FakeFontSource(
            sizes = mapOf("Heavy.otf" to 300000L),
            payloads = mapOf("Heavy.otf" to null),
        )
        val outcome = FontLoadPolicy.evaluate(
            identity = "Heavy.otf",
            source = source,
            budgetBytes = 204800,
            constructHandle = { error("构造缝不应被调用") },
        )
        assertEquals(true, outcome is FontLoadOutcome.RejectedOversize)
        val rejected = outcome as FontLoadOutcome.RejectedOversize
        assertEquals("Heavy.otf", rejected.identity)
        assertEquals(300000L, rejected.bytes)
        assertEquals(204800L, rejected.budgetBytes)
    }
}
