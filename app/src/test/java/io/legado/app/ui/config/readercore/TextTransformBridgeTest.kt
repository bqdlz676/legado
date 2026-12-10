package io.legado.app.ui.config.readercore

import io.legado.app.core.host.texttransform.TextTransformStage
import io.legado.app.core.host.texttransform.TransformKind
import io.legado.app.ui.config.readercore.bridge.TextTransformBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 文本变换桥接缝单测：经 [TextTransformBridge] 对 core 变换状态机做行为断言。
 *
 * 三类等价断言：
 *  - app 行为不变：app 繁简类型 1/2 映射到 core 变换；空原文不入账；
 *  - 确实走 core：载入 / 应用 / 撤销事件经桥进入 Host，幂等 / 未命中 / 驳回计数可观测；
 *  - 边界换算正确：查表未命中原样保留，Undo 栈回退到原文。
 */
class TextTransformBridgeTest {

    @Test
    fun `traditional maps known chars and keeps stack`() {
        val bridge = TextTransformBridge()
        bridge.load("读书们")
        bridge.apply(TransformKind.TRADITIONAL)
        assertEquals(TextTransformStage.Ready, bridge.stage())
        assertEquals("讀書們", bridge.state().current)
        assertEquals(listOf(TransformKind.TRADITIONAL), bridge.state().applied)
    }

    @Test
    fun `unmapped chars are preserved and counted as missed`() {
        val bridge = TextTransformBridge()
        bridge.load("你好")
        bridge.apply(TransformKind.TRADITIONAL)
        assertEquals("你好", bridge.state().current)
        // core countUnmapped：「你」(U+4F60)、「好」(U+597D) 均在 CJK 基本区且不在 20 字繁简对照表内，逐字未命中 → missedCount=2。
        assertEquals(2, bridge.stats().snapshot()["missedCount"])
    }

    @Test
    fun `repeating same transform is idempotent`() {
        val bridge = TextTransformBridge()
        bridge.load("读书们")
        bridge.apply(TransformKind.TRADITIONAL)
        bridge.apply(TransformKind.TRADITIONAL)
        assertEquals("讀書們", bridge.state().current)
        assertEquals(1, bridge.stats().snapshot()["idempotentCount"])
    }

    @Test
    fun `undo rolls back to original text`() {
        val bridge = TextTransformBridge()
        bridge.load("读书们")
        bridge.apply(TransformKind.TRADITIONAL)
        bridge.undo()
        assertEquals("读书们", bridge.state().current)
        assertTrue(bridge.state().applied.isEmpty())
    }

    @Test
    fun `app converter type maps to core kind and unknown is no op`() {
        val bridge = TextTransformBridge()
        bridge.load("读书们")
        bridge.applyConverterType(2)
        assertEquals("讀書們", bridge.state().current)
        bridge.reset()
        bridge.load("讀書們")
        bridge.applyConverterType(1)
        assertEquals("读书们", bridge.state().current)
        bridge.applyConverterType(0)
        assertEquals("读书们", bridge.state().current)
        assertEquals(0, bridge.stats().snapshot()["rejectedCount"])
    }

    @Test
    fun `empty original lands empty`() {
        val bridge = TextTransformBridge()
        bridge.load("")
        assertEquals(TextTransformStage.Empty, bridge.stage())
        // core 仅在 Undo 空栈时计 rejectedCount；Load 空原文不入驳回账，rejectedCount 保持 0。
        assertEquals(0, bridge.stats().snapshot()["rejectedCount"])
    }
}
