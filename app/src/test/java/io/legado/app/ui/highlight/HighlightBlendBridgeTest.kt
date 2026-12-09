package io.legado.app.ui.highlight

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 桥接断言：经 [HighlightBlendBridge] 回读 core DimmaskHost 的两层并联暗度。
 * 公式手算：merged = sysDark + mask − sysDark · mask。
 */
class HighlightBlendBridgeTest {

    private val bridge = HighlightBlendBridge()
    // core 内部以 Float 合成（0.3f 转 double = 0.30000001192092896），
    // 断言容差必须大于 Float 粒度（~6e-8），否则比的是类型转换误差而不是公式。
    private val eps = 1e-6

    @Test
    fun `mask only on full bright passes through`() {
        assertEquals(0.30, bridge.union(0.0, 0.30), eps)
    }

    @Test
    fun `system half dark and mask compose by union formula`() {
        // sysDark=0.5，mask=0.30：0.5 + 0.30 − 0.5·0.30 = 0.65。
        assertEquals(0.65, bridge.union(0.50, 0.30), eps)
    }

    @Test
    fun `zero layers compose zero`() {
        assertEquals(0.0, bridge.union(0.0, 0.0), eps)
    }
}
