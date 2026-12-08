package io.legado.app.help.bubble

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * W06b 注册接线 · Provider 链与优先级装配验收（纯 JVM，不依赖 Android 运行时）。
 *
 * 覆盖：三件新 Provider 均在册、冻结相对次序、重复注册幂等、空链、未知 Provider 不入链、
 * 同级优先级稳定次序、默认链按集中常量表排序。被测对象为 [BubbleProviderRegistry] 的纯函数
 * 与 [BubbleResolver.registeredChain] 元数据链，不触发任何字典 / 索引查询。
 */
class BubbleProviderRegistrationTest {

    /** 链外桩件：不属于默认装配任何槽位，用于证明未知 Provider 不会被注册表夹带。 */
    private object ForeignStub : BubbleProvider

    private fun chain() = BubbleProviderRegistry.assemble(BubbleProviderRegistry.defaultRegistrations())

    private fun registration(slot: BubbleSlot, provider: Any? = null) =
        BubbleRegistration(slot, provider)

    // ---------- 注册在册 ----------

    @Test
    fun `three new providers are registered in default chain`() {
        val chain = chain()

        val coPresence = chain.single { it.slot == BubbleSlot.CO_PRESENCE }
        val appearIndex = chain.single { it.slot == BubbleSlot.APPEAR_INDEX }
        val commonPrefix = chain.single { it.slot == BubbleSlot.COMMON_PREFIX }

        assertSame(CoPresenceProvider, coPresence.provider)
        assertSame(AppearIndexProvider, appearIndex.provider)
        assertSame(CommonPrefixProvider, commonPrefix.provider)
    }

    @Test
    fun `resolver default assembly exposes the assembled chain`() {
        val chain = BubbleResolver.registeredChain()
        assertEquals(
            setOf(
                BubbleSlot.CO_PRESENCE,
                BubbleSlot.APPEAR_INDEX,
                BubbleSlot.COMMON_PREFIX,
            ),
            chain.filter {
                it.slot == BubbleSlot.CO_PRESENCE ||
                    it.slot == BubbleSlot.APPEAR_INDEX ||
                    it.slot == BubbleSlot.COMMON_PREFIX
            }.map { it.slot }.toSet(),
        )
    }

    // ---------- 优先级次序 ----------

    @Test
    fun `frozen order coPresence beats appearIndex beats commonPrefix`() {
        val chain = chain()
        val coPresenceIdx = chain.indexOfFirst { it.slot == BubbleSlot.CO_PRESENCE }
        val appearIdx = chain.indexOfFirst { it.slot == BubbleSlot.APPEAR_INDEX }
        val prefixIdx = chain.indexOfFirst { it.slot == BubbleSlot.COMMON_PREFIX }

        assertTrue("同场人物必须在首末出场之前", coPresenceIdx >= 0 && coPresenceIdx < appearIdx)
        assertTrue("首末出场必须在常见词前缀之前", appearIdx < prefixIdx)

        assertTrue(BubbleProviderRegistry.compareSlots(BubbleSlot.CO_PRESENCE, BubbleSlot.APPEAR_INDEX) < 0)
        assertTrue(BubbleProviderRegistry.compareSlots(BubbleSlot.APPEAR_INDEX, BubbleSlot.COMMON_PREFIX) < 0)
        assertTrue(
            BubbleProviderRegistry.compareSlots(BubbleSlot.CO_PRESENCE, BubbleSlot.COMMON_PREFIX) < 0,
        )
    }

    @Test
    fun `default chain is non decreasing by centralized priority table`() {
        val chain = chain()
        val priorities = chain.map { it.slot.priority }
        assertEquals(priorities.sorted(), priorities)
        // 11 个槽位全部在册（既有骨架 8 + W06 两件 + W07 一件 + Missing 兜底）。
        assertEquals(11, chain.size)
        assertEquals(BubbleSlot.entries.toSet(), chain.map { it.slot }.toSet())
    }

    // ---------- 装配纯函数边界 ----------

    @Test
    fun `duplicate registration of same slot is idempotent and keeps first entry`() {
        val first = registration(BubbleSlot.CO_PRESENCE, CoPresenceProvider)
        val duplicate = registration(BubbleSlot.CO_PRESENCE, ForeignStub)

        val assembled = BubbleProviderRegistry.assemble(listOf(first, duplicate))

        assertEquals(1, assembled.size)
        assertSame(BubbleSlot.CO_PRESENCE, assembled.single().slot)
        assertSame(CoPresenceProvider, assembled.single().provider)
        assertFalse("后到的重复注册不得覆盖先登记件", assembled.single().provider === ForeignStub)
    }

    @Test
    fun `empty registration input yields empty chain without fallback slot`() {
        val assembled = BubbleProviderRegistry.assemble(emptyList())
        assertEquals(emptyList<BubbleRegistration>(), assembled)
    }

    @Test
    fun `unknown provider is not carried by default chain`() {
        val chain = chain()
        assertFalse(chain.any { it.provider === ForeignStub })
        // 未知 Provider 只有在被显式登记时才进链；注册表不自行补造槽位。
        val assembled = BubbleProviderRegistry.assemble(listOf(registration(BubbleSlot.PERSON, ForeignStub)))
        assertEquals(BubbleSlot.PERSON, assembled.single().slot)
        assertSame(ForeignStub, assembled.single().provider)
    }

    @Test
    fun `equal priority keeps stable registration order in both directions`() {
        // 同级次序不依赖槽位声明序：输入什么先后，输出就保留什么先后（稳定排序）。
        val tieOrder = listOf(BubbleSlot.DATE, BubbleSlot.ALLUSION)
        val tiePriority: (BubbleRegistration) -> Int = { 0 }

        val forward = BubbleProviderRegistry.assemble(
            tieOrder.map { registration(it) },
            tiePriority,
        )
        assertEquals(tieOrder, forward.map { it.slot })

        val reversed = BubbleProviderRegistry.assemble(
            tieOrder.reversed().map { registration(it) },
            tiePriority,
        )
        assertEquals(tieOrder.reversed(), reversed.map { it.slot })
    }

    @Test
    fun `compareSlots returns zero for the same slot`() {
        assertEquals(
            0,
            BubbleProviderRegistry.compareSlots(BubbleSlot.PLACE, BubbleSlot.PLACE),
        )
    }
}
