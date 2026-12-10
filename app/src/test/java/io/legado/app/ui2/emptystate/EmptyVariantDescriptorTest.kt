package io.legado.app.ui2.emptystate

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 空态三变体外观描述纯 JVM 校验：徽记 / 动作键 / 可点性逐变体核对，不实例化 Compose。
 * 改坏任一差异档（三变体共用一套徽记或按钮）本用例红；文案回落为空也会红。
 */
class EmptyVariantDescriptorTest {

    @Test
    fun `三变体徽记互不相同`() {
        // 红点：三变体落到同一画法，空态视觉失去区分，本用例红。
        val icons = EmptyVariant.values().map { it.descriptor.icon }
        assertEquals(3, icons.toSet().size)
    }

    @Test
    fun `检索无果变体不渲染动作键`() {
        // 红点：无结果态补出就地按钮，把「搜了没有」误导成可恢复操作，本用例红。
        assertFalse(EmptyVariant.SearchNoResult.descriptor.hasAction)
        assertNull(EmptyVariant.SearchNoResult.defaultCopy.actionLabel)
    }

    @Test
    fun `首启与不可用变体保留动作键`() {
        assertTrue(EmptyVariant.FirstRun.descriptor.hasAction)
        assertTrue(EmptyVariant.Unavailable.descriptor.hasAction)
    }

    @Test
    fun `三变体块体自身均不响应点击`() {
        // 红点：把整块做成可点，会出现「看起来能点、点不动」的静默失效；动作只走独立按钮。
        EmptyVariant.values().forEach {
            assertFalse(it.descriptor.blockInteractive)
        }
    }

    @Test
    fun `三变体默认标题与说明均非空`() {
        EmptyVariant.values().forEach {
            assertTrue(it.name, it.defaultCopy.title.isNotBlank())
            assertTrue(it.name, it.defaultCopy.description.isNotBlank())
        }
    }

    @Test
    fun `动作键文案按变体落档`() {
        assertEquals("刷新", EmptyVariant.FirstRun.defaultCopy.actionLabel)
        assertNull(EmptyVariant.SearchNoResult.defaultCopy.actionLabel)
        assertEquals("重试", EmptyVariant.Unavailable.defaultCopy.actionLabel)
    }
}
