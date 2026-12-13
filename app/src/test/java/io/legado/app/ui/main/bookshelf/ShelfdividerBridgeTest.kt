package io.legado.app.ui.main.bookshelf

import io.legado.app.core.host.shelfdivider.ShelfdividerRole
import io.legado.app.core.host.shelfdivider.ShelfdividerStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架隔板桥接行为单测：经 [ShelfdividerBridge] 对 core 隔板状态机做断言。
 * 断言对象为隔板序列 / 折叠态 / 阶段枚举 / 处置标记 / 计数，数值按 core 实现真实输出手算得出，
 * 改坏行为即变红，不做子串放宽。纯 JVM：仅 org.junit，无 Android / Compose / Room。
 */
class ShelfdividerBridgeTest {

    private fun bridge() = ShelfdividerBridge()

    private fun facet(index: Long, count: Int = 3) =
        ShelfGroupFacet(groupId = index, label = "组$index", count = count, selected = false)

    @Test
    fun `initial snapshot empty and expanded`() {
        val bridge = bridge()
        assertEquals(ShelfdividerStage.Empty, bridge.stage())
        assertTrue(bridge.snapshot().specs.isEmpty())
        assertFalse(bridge.snapshot().collapsed)
        assertEquals(0, bridge.stats().eventTotal)
    }

    @Test
    fun `dataReady facets translate to specs and repeat deterministically`() {
        val bridge = bridge()
        val facets = listOf(facet(0), facet(1), facet(2))
        bridge.dataReady(bridge.specsOf(facets))
        val first = bridge.snapshot()
        assertEquals(3, first.specs.size)
        assertEquals(0, first.specs.first().afterIndex)
        assertEquals(ShelfdividerStage.Ready, bridge.stage())

        // 同一输入两次产出一致结果：再推同一提案，隔板序列不变。
        bridge.dataReady(bridge.specsOf(facets))
        assertEquals(first.specs, bridge.snapshot().specs)
    }

    @Test
    fun `single group rejected and keeps empty`() {
        val bridge = bridge()
        bridge.dataReady(bridge.specsOf(listOf(facet(0))))
        assertEquals(1, bridge.stats().rejectedCount)
        assertEquals(ShelfdividerRole.REJECTED, bridge.lastMark())
        assertTrue(bridge.snapshot().specs.isEmpty())
        assertEquals(ShelfdividerStage.Empty, bridge.stage())
    }

    @Test
    fun `collapse halves thickness and counts thinned`() {
        val bridge = bridge()
        bridge.dataReady(bridge.specsOf(listOf(facet(0), facet(1))))
        bridge.setCollapsed(true)
        assertTrue(bridge.snapshot().collapsed)
        assertEquals(3f, bridge.snapshot().specs.first().thicknessDp, 0f)
        assertEquals(2, bridge.stats().thinnedCount)
        assertEquals(ShelfdividerRole.THINNED, bridge.lastMark())
    }

    @Test
    fun `repeat same collapsed flag does not double thin`() {
        val bridge = bridge()
        bridge.dataReady(bridge.specsOf(listOf(facet(0), facet(1))))
        bridge.setCollapsed(true)
        val thinned = bridge.stats().thinnedCount
        // 幂等：同值再推不重复减薄，标记回落 PLAIN。
        bridge.setCollapsed(true)
        assertEquals(thinned, bridge.stats().thinnedCount)
        assertEquals(ShelfdividerRole.PLAIN, bridge.lastMark())
    }

    @Test
    fun `collapse before data ready out of order stays collapsed`() {
        // 乱序不崩：先折叠、再载入隔板，新载入隔板同口径减薄并保持折叠态。
        val bridge = bridge()
        bridge.setCollapsed(true)
        bridge.dataReady(bridge.specsOf(listOf(facet(0), facet(1))))
        assertTrue(bridge.snapshot().collapsed)
        assertEquals(3f, bridge.snapshot().specs.first().thicknessDp, 0f)
        assertEquals(2, bridge.stats().thinnedCount)
    }

    @Test
    fun `non finite thickness fails and keeps rejected mark`() {
        val bridge = bridge()
        bridge.dataReady(
            listOf(
                bridge.specsOf(listOf(facet(0))).first().copy(thicknessDp = Float.NaN),
                bridge.specsOf(listOf(facet(1))).first(),
            ),
        )
        assertEquals(ShelfdividerStage.Failed, bridge.stage())
        assertTrue(bridge.stats().rejectedCount >= 1)
    }

    @Test
    fun `reset clears specs but keeps event total`() {
        val bridge = bridge()
        bridge.dataReady(bridge.specsOf(listOf(facet(0), facet(1))))
        bridge.setCollapsed(true)
        bridge.reset()
        assertTrue(bridge.snapshot().specs.isEmpty())
        assertFalse(bridge.snapshot().collapsed)
        assertEquals(ShelfdividerStage.Empty, bridge.stage())
        // reset 也计一次 dispatch：载入 + 折叠 + reset = 3。
        assertEquals(3, bridge.stats().eventTotal)
    }
}
