package io.legado.app.ui.config.readercore

import io.legado.app.core.host.typescale.TypescaleHostState
import io.legado.app.ui.config.readercore.bridge.TypeScaleBridge
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 字号分级桥接缝单测：经 [TypeScaleBridge] 对 core 分级状态机做行为断言。
 *
 * 三类等价断言：
 *  - app 行为不变：app 连续倍率就近落 core 档位；sp 经密度折 px；各级字号 / 缩进 / 标点宽
 *    与 core 一致；
 *  - 确实走 core：评估事件经桥进入 Host，Ready / Degraded / Failed 计数可观测；
 *  - 边界换算正确：边缘基准字号降级，越界基准 / 档位落 Failed。
 */
class TypeScaleBridgeTest {

    @Test
    fun `level maps continuous scale to nearest core ratio`() {
        val bridge = TypeScaleBridge()
        assertEquals(-2, bridge.levelForScale(0.5f))
        assertEquals(0, bridge.levelForScale(1.0f))
        assertEquals(4, bridge.levelForScale(1.6f))
    }

    @Test
    fun `base level zero computes font indent and punctuation`() {
        val bridge = TypeScaleBridge()
        bridge.evaluate(baseSp = 16f, scale = 1.0f, density = 1f, nowMs = 1000L)
        assertEquals(TypescaleHostState.Ready, bridge.hostState())
        assertEquals(16, bridge.latest().fontPx)
        assertEquals(32, bridge.latest().firstLineIndentPx)
        assertEquals(8, bridge.latest().punctuationSlotPx)
        assertEquals(1, bridge.stats().snapshot()["readyCount"])
    }

    @Test
    fun `higher level scales font by per mille`() {
        val bridge = TypeScaleBridge()
        bridge.evaluate(baseSp = 16f, scale = 1.15f, density = 1f)
        // 1.15 就近落档位 2（1150）：16 × 1150 / 1000 = 18
        assertEquals(2, bridge.latest().level)
        assertEquals(18, bridge.latest().fontPx)
        assertEquals(36, bridge.latest().firstLineIndentPx)
        assertEquals(9, bridge.latest().punctuationSlotPx)
    }

    @Test
    fun `edge base font is degraded by core`() {
        val bridge = TypeScaleBridge()
        bridge.evaluate(baseSp = 10f, scale = 1.0f, density = 1f)
        assertEquals(TypescaleHostState.Degraded, bridge.hostState())
        assertEquals(10, bridge.latest().fontPx)
        assertEquals(1, bridge.stats().snapshot()["degradedCount"])
    }

    @Test
    fun `out of range base font lands failed`() {
        val bridge = TypeScaleBridge()
        // core 判废口径：基准字号 ≤0、超出硬上限 64px，或档位越界（-2…+4）。
        // 70sp×密度1 = 70px > 64 硬上限 → Failed，failedCount=1；5px 落在舒适/边缘之间的空档，core 不判废。
        bridge.evaluate(baseSp = 70f, scale = 1.0f, density = 1f)
        assertEquals(TypescaleHostState.Failed, bridge.hostState())
        assertEquals(1, bridge.stats().snapshot()["failedCount"])
    }
}
