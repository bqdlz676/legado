package io.legado.app.core.globe

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * LOD 分级单测：裸阈值三档、迟滞带宽内不抖动换档、越过带宽才切换、morph 帧推进收敛。
 */
class GlobeLodPolicyTest {

    @Test
    fun `raw level picks band by distance ratio`() {
        assertEquals(GlobeLodLevel.LOD0, GlobeLodPolicy.rawLevel(4.0))
        assertEquals(GlobeLodLevel.LOD1, GlobeLodPolicy.rawLevel(2.0))
        assertEquals(GlobeLodLevel.LOD2, GlobeLodPolicy.rawLevel(0.5))
    }

    @Test
    fun `hysteresis keeps current level inside boundary band`() {
        // LOD0 在 2.95R：未越过 FAR - margin = 2.8 的降档线，保持 LOD0 不抖动。
        val far = GlobeLodPolicy.select(GlobeLodState.initial(GlobeLodLevel.LOD0), 2.95)
        assertEquals(GlobeLodLevel.LOD0, far.target)

        // LOD2 在 1.05R：未越过 NEAR + margin = 1.2 的升档线，保持 LOD2 不抖动。
        val near = GlobeLodPolicy.select(GlobeLodState.initial(GlobeLodLevel.LOD2), 1.05)
        assertEquals(GlobeLodLevel.LOD2, near.target)

        // LOD1 在 3.0R 正阈值点：两侧带宽都未越过，保持 LOD1。
        val mid = GlobeLodPolicy.select(GlobeLodState.initial(GlobeLodLevel.LOD1), 3.0)
        assertEquals(GlobeLodLevel.LOD1, mid.target)
    }

    @Test
    fun `crossing bandwidth switches level`() {
        // 中距推远到 3.3R（> 3.0 + 0.2）→ LOD0。
        val toFar = GlobeLodPolicy.select(GlobeLodState.initial(GlobeLodLevel.LOD1), 3.3)
        assertEquals(GlobeLodLevel.LOD0, toFar.target)
        assertEquals(GlobeLodPolicy.MORPH_FRAMES, toFar.framesLeft)

        // 中距拉进到 0.7R（< 1.0 - 0.2）→ LOD2。
        val toNear = GlobeLodPolicy.select(GlobeLodState.initial(GlobeLodLevel.LOD1), 0.7)
        assertEquals(GlobeLodLevel.LOD2, toNear.target)
    }

    @Test
    fun `morph frames advance and settle on target`() {
        var state = GlobeLodPolicy.select(GlobeLodState.initial(GlobeLodLevel.LOD1), 3.3)
        assertTrue(state.isMorphing)

        repeat(GlobeLodPolicy.MORPH_FRAMES) {
            state = GlobeLodPolicy.advance(state)
        }
        assertEquals(GlobeLodLevel.LOD0, state.current)
        assertFalse(state.isMorphing)
        assertEquals(1f, GlobeLodPolicy.morphProgress(state), 1e-6f)
    }

    @Test
    fun `blend weight stays clamped between near and far ratio`() {
        assertEquals(0f, GlobeLodPolicy.blendWeight(0.5), 1e-6f)
        assertEquals(1f, GlobeLodPolicy.blendWeight(4.0), 1e-6f)
    }
}
