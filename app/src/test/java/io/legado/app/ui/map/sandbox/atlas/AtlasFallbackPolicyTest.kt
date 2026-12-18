package io.legado.app.ui.map.sandbox.atlas

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 图集回落策略单测（纯 JVM）。
 *
 * 规格 MAP-ATLAS-01 kill switch：图集失败回落单张纹理慢渲染，下次成功恢复合批。
 * 这里断言失败 / 恢复往返、原因记录与失败计数；策略本身不碰粒子与核心画质。
 */
class AtlasFallbackPolicyTest {

    @Test
    fun `失败降级慢渲染并记录原因`() {
        val policy = AtlasFallbackPolicy()

        policy.onAtlasFailure(AtlasFailureReason.PACK_FAILED)

        assertEquals(RenderMode.SINGLE_TEXTURE_SLOW, policy.mode)
        assertTrue(policy.isFallback)
        assertEquals(AtlasFailureReason.PACK_FAILED, policy.lastFailure)
        assertEquals(1, policy.failureCount)
    }

    @Test
    fun `成功后恢复合批并清空原因`() {
        val policy = AtlasFallbackPolicy()
        policy.onAtlasFailure(AtlasFailureReason.GPU_MEMORY_PRESSURE)
        policy.onAtlasSuccess()

        assertEquals(RenderMode.ATLAS_BATCHED, policy.mode)
        assertFalse(policy.isFallback)
        assertNull(policy.lastFailure)
    }

    @Test
    fun `失败恢复再失败计数逐次累加`() {
        val policy = AtlasFallbackPolicy()

        policy.onAtlasFailure(AtlasFailureReason.PACK_FAILED)
        assertEquals(1, policy.failureCount)

        policy.onAtlasSuccess()
        assertEquals(1, policy.failureCount)
        assertNull(policy.lastFailure)

        policy.onAtlasFailure(AtlasFailureReason.LOAD_FAILED)
        assertEquals(2, policy.failureCount)
        assertEquals(AtlasFailureReason.LOAD_FAILED, policy.lastFailure)
        assertEquals(RenderMode.SINGLE_TEXTURE_SLOW, policy.mode)
    }
}
