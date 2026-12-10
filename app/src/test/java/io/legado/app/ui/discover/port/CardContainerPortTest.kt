package io.legado.app.ui.discover.port

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FU-202 [CardContainerPort] 单测：六类空态卡占位、规格回读、未知类别兜底不抛。
 */
class CardContainerPortTest {

    private val port: CardContainerPort = SixCardContainerPort

    @Test
    fun `六类 wire 名闭集恰为六类`() {
        assertEquals(6, CardContainerKinds.all.size)
        assertEquals(
            listOf("TODAY", "PERSON", "PLACE", "ALLUSION", "BOOK", "TOPIC"),
            CardContainerKinds.all,
        )
    }

    @Test
    fun `今日卡容器规格回读具体值`() {
        val container = port.containerFor(CardContainerKinds.TODAY)
        assertEquals("card-today", container.id)
        assertEquals(96, container.minHeightDp)
        assertTrue(container.emptyCard)
    }

    @Test
    fun `人物卡容器规格回读具体值`() {
        val container = port.containerFor(CardContainerKinds.PERSON)
        assertEquals("card-person", container.id)
        assertEquals(120, container.minHeightDp)
        assertTrue(container.emptyCard)
    }

    @Test
    fun `地点卡容器规格回读具体值`() {
        val container = port.containerFor(CardContainerKinds.PLACE)
        assertEquals("card-place", container.id)
        assertEquals(120, container.minHeightDp)
        assertTrue(container.emptyCard)
    }

    @Test
    fun `典故卡容器规格回读具体值`() {
        val container = port.containerFor(CardContainerKinds.ALLUSION)
        assertEquals("card-allusion", container.id)
        assertEquals(140, container.minHeightDp)
        assertTrue(container.emptyCard)
    }

    @Test
    fun `书籍卡容器规格回读具体值`() {
        val container = port.containerFor(CardContainerKinds.BOOK)
        assertEquals("card-book", container.id)
        assertEquals(140, container.minHeightDp)
        assertTrue(container.emptyCard)
    }

    @Test
    fun `专题卡容器规格回读具体值`() {
        val container = port.containerFor(CardContainerKinds.TOPIC)
        assertEquals("card-topic", container.id)
        assertEquals(120, container.minHeightDp)
        assertTrue(container.emptyCard)
    }

    @Test
    fun `六类默认均为空态卡占位 槽位不摘除`() {
        CardContainerKinds.all.forEach { kind ->
            assertTrue(port.containerFor(kind).emptyCard)
        }
    }

    @Test
    fun `六类最小高度均为正数 手卷长度稳定`() {
        CardContainerKinds.all.forEach { kind ->
            assertTrue(port.containerFor(kind).minHeightDp > 0)
        }
    }

    @Test
    fun `未知类别回退兜底容器 不抛穿透`() {
        val container = port.containerFor("NO_SUCH_KIND")
        assertEquals(StaticCardContainerPort.FALLBACK.id, container.id)
        assertEquals(StaticCardContainerPort.DEFAULT_MIN_HEIGHT_DP, container.minHeightDp)
        assertTrue(container.emptyCard)
    }

    @Test
    fun `空字符串类别同样回落兜底容器`() {
        val container = port.containerFor("")
        assertEquals("fallback", container.id)
        assertEquals(96, container.minHeightDp)
        assertTrue(container.emptyCard)
    }

    @Test
    fun `容器数据类字段逐项回读`() {
        val container = CardContainer(id = "custom-x", minHeightDp = 48, emptyCard = false)
        assertEquals("custom-x", container.id)
        assertEquals(48, container.minHeightDp)
        assertFalse(container.emptyCard)
    }

    @Test
    fun `同一类别两次取到同一规格实例`() {
        val first = port.containerFor(CardContainerKinds.BOOK)
        val second = port.containerFor(CardContainerKinds.BOOK)
        assertSame(first, second)
    }

    @Test
    fun `自定义映射可覆盖默认类别 其余类别回落兜底`() {
        val custom = CardContainer("custom-book", 200, emptyCard = false)
        val customPort = StaticCardContainerPort(mapOf(CardContainerKinds.BOOK to custom))

        assertSame(custom, customPort.containerFor(CardContainerKinds.BOOK))
        assertEquals("fallback", customPort.containerFor(CardContainerKinds.TODAY).id)
        assertFalse(customPort.containerFor(CardContainerKinds.BOOK).emptyCard)
    }

    @Test
    fun `空映射任意类别均回落兜底容器`() {
        val emptyPort = StaticCardContainerPort(emptyMap())
        CardContainerKinds.all.forEach { kind ->
            assertSame(StaticCardContainerPort.FALLBACK, emptyPort.containerFor(kind))
        }
    }
}
