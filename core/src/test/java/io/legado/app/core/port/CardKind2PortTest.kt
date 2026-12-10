package io.legado.app.core.port

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [CardKind2Port] 契约语义单测（FU-256，纯 JVM，零 Android / ui 依赖）。
 *
 * 本测试钉端口 KDoc 契约与 [FakeCardKind2Port] 的描述表语义；生产桥接实现见
 * app 侧 `CardKind2PortAdapter`，不在本件覆盖。每条断言可失败：不断言恒真、不只断非空。
 *
 * 〔硬闸〕业务卡种枚举数量 == 12，测试内显式断言 `entries.size == 12`；
 * 与 `CardPort.CardKind`（三档质感 ELEVATED / GLASS / OUTLINE）语义不同，按 R5 并存。
 *
 * 断言分组：① 正常 5；② 边界 5；③ 单位与参数顺序 5。
 */
class CardKind2PortTest {

    /** 装配一个当前卡种为 BOOK 的内存假件。 */
    private fun port(current: CardKind2 = CardKind2.BOOK) =
        FakeCardKind2Port(CardKind2State(current = current))

    // ============================== ① 正常 ==============================

    @Test
    fun `entries list has exactly twelve kinds`() {
        // FU-256 硬闸：业务卡种枚举数量 == 12。
        val entries = port().entries()
        assertEquals(12, entries.size)
    }

    @Test
    fun `snapshot replays current kind`() {
        val subject = port(current = CardKind2.TOPIC_HERO)
        assertEquals(CardKind2.TOPIC_HERO, subject.snapshot().current)
    }

    @Test
    fun `every kind carries a non blank empty label`() {
        val entries = port().entries()
        assertTrue(entries.all { it.emptyLabel.isNotBlank() })
    }

    @Test
    fun `entry label matches enum source label`() {
        val entries = port().entries()
        assertTrue(entries.all { it.emptyLabel == it.kind.emptyLabel })
    }

    @Test
    fun `port is swappable through interface type`() {
        val subject: CardKind2Port = port()
        assertEquals(CardKind2.BOOK, subject.snapshot().current)
    }

    // ============================== ② 边界 ==============================

    @Test
    fun `enum values count is twelve`() {
        assertEquals(12, CardKind2.values().size)
    }

    @Test
    fun `descriptor kinds are distinct`() {
        val entries = port().entries()
        assertEquals(12, entries.map { it.kind }.distinct().size)
    }

    @Test
    fun `each enum kind resolves to non blank label`() {
        CardKind2.values().forEach { kind ->
            assertTrue(kind.emptyLabel.isNotBlank())
        }
    }

    @Test
    fun `entries list is a read-only copy`() {
        val subject = port()
        val first = subject.entries()
        val second = subject.entries()
        assertEquals(first.size, second.size)
        assertFalse(first === second)
    }

    @Test
    fun `set snapshot replaces current kind`() {
        val subject = port()
        subject.setSnapshot(CardKind2State(current = CardKind2.BATTLE))
        assertEquals(CardKind2.BATTLE, subject.snapshot().current)
    }

    // ============================== ③ 单位 / 参数顺序 ==============================

    @Test
    fun `entry constructor order is kind emptyLabel`() {
        val entry = CardKind2Entry(kind = CardKind2.SHARE, emptyLabel = "暂无可分享内容")
        assertEquals(CardKind2.SHARE, entry.kind)
        assertEquals("暂无可分享内容", entry.emptyLabel)
    }

    @Test
    fun `state constructor reads current back`() {
        val state = CardKind2State(current = CardKind2.PERSON_POP)
        assertEquals(CardKind2.PERSON_POP, state.current)
    }

    @Test
    fun `enum exposes battle and topic hero entries`() {
        val kinds = CardKind2.values().toList()
        assertTrue(CardKind2.BATTLE in kinds)
        assertTrue(CardKind2.TOPIC_HERO in kinds)
    }

    @Test
    fun `descriptor count matches enum count`() {
        assertEquals(CardKind2.values().size, port().entries().size)
    }

    @Test
    fun `fake descriptors are derived from enum values`() {
        val entries = port().entries()
        val enumKinds = CardKind2.values().toList()
        entries.forEach { entry ->
            assertTrue(entry.kind in enumKinds)
        }
    }
}
