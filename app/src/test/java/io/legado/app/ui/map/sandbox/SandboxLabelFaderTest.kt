package io.legado.app.ui.map.sandbox

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

/**
 * SandboxLabelFader 标签淡入淡出状态机单测（纯 JVM，不依赖 Android / Robolectric）。
 *
 * 口径：时间由测试逐帧传入，断言全部落在数值上 —— 起点 alpha、smoothstep 中点、
 * 夹上限、不瞬灭、复现不闪回、outStartMs 不被重复调用重置、时钟倒退兜底、除零兜底、
 * 槽位封顶、清空、遍历计数一致、区间闭包、反复进出自洽。
 */
class SandboxLabelFaderTest {

    private companion object {
        private const val EPS = 1e-4f
        private const val FADE_IN = 180L
        private const val FADE_OUT = 220L
    }

    
    /** JUnit4 无 (Float,Float,Float) 重载断言；统一转 Double 比较，避免实参为 Double 字面量时解码失败。 */
    private fun assertNear(expected: Float, actual: Float, eps: Float = EPS) {
        assertEquals(expected.toDouble(), actual.toDouble(), eps.toDouble())
    }

@Test
    fun `首次出现alpha从0起`() {
        val fader = SandboxLabelFader(fadeInMs = FADE_IN, fadeOutMs = FADE_OUT)
        fader.update(0L, listOf("a"))
        assertNear(0f, fader.alphaOf("a"))
    }

    @Test
    fun `淡入中点约05因smoothstep在05时刻等于05`() {
        val fader = SandboxLabelFader(fadeInMs = FADE_IN, fadeOutMs = FADE_OUT)
        fader.update(0L, listOf("a"))
        fader.update(FADE_IN / 2, listOf("a"))
        assertNear(0.5f, fader.alphaOf("a"), EPS)
    }

    @Test
    fun `淡入结束恰为1且不超1`() {
        val fader = SandboxLabelFader(fadeInMs = FADE_IN, fadeOutMs = FADE_OUT)
        fader.update(0L, listOf("a"))
        fader.update(FADE_IN, listOf("a"))
        assertNear(1f, fader.alphaOf("a"))
        // 巨卡帧后时间远超淡入窗口：alpha 封顶 1，不外溢。
        fader.update(5_000L, listOf("a"))
        assertNear(1f, fader.alphaOf("a"))
        assertTrue(fader.alphaOf("a") <= 1f)
    }

    @Test
    fun `消失后立刻alpha仍接近1不瞬灭`() {
        val fader = SandboxLabelFader(fadeInMs = FADE_IN, fadeOutMs = FADE_OUT)
        fader.update(0L, listOf("a"))
        fader.update(FADE_IN, listOf("a"))
        assertNear(1f, fader.alphaOf("a"))
        // 同帧从可见列表消失：淡出起点锚定 1，不能硬切成 0。
        fader.update(FADE_IN, emptyList())
        val alpha = fader.alphaOf("a")
        assertTrue("消失瞬间 alpha=$alpha 应接近 1", alpha > 0.9f)
    }

    @Test
    fun `淡出中点约05`() {
        val fader = SandboxLabelFader(fadeInMs = FADE_IN, fadeOutMs = FADE_OUT)
        fader.update(0L, listOf("a"))
        fader.update(FADE_IN, listOf("a"))
        fader.update(FADE_IN, emptyList())
        fader.update(FADE_IN + FADE_OUT / 2, emptyList())
        assertNear(0.5f, fader.alphaOf("a"), EPS)
    }

    @Test
    fun `淡出结束后下一帧剔除activeCount减一`() {
        val fader = SandboxLabelFader(fadeInMs = FADE_IN, fadeOutMs = FADE_OUT)
        fader.update(0L, listOf("a"))
        fader.update(FADE_IN, listOf("a"))
        assertEquals(1, fader.activeCount())
        fader.update(FADE_IN, emptyList())
        // 淡出窗口走完：alpha 已到 0，本帧不可见。
        fader.update(FADE_IN + FADE_OUT, emptyList())
        assertEquals(0, fader.activeCount())
        // 再下一帧：槽位真正摘除，alphaOf 回落 0。
        fader.update(FADE_IN + FADE_OUT + 16L, emptyList())
        assertEquals(0, fader.activeCount())
        assertNear(0f, fader.alphaOf("a"))
    }

    @Test
    fun `淡出中途复现不闪回0且alpha单调不降`() {
        val fader = SandboxLabelFader(fadeInMs = FADE_IN, fadeOutMs = FADE_OUT)
        fader.update(0L, listOf("a"))
        fader.update(FADE_IN, listOf("a"))
        fader.update(FADE_IN, emptyList())
        // 淡出走到一半。
        fader.update(FADE_IN + FADE_OUT / 2, emptyList())
        val midOut = fader.alphaOf("a")
        assertTrue(midOut in 0f..1f)
        // 同帧复现：锚定当前 alpha 回 in，不能跳回 0 再升。
        fader.update(FADE_IN + FADE_OUT / 2, listOf("a"))
        val back = fader.alphaOf("a")
        assertTrue("复现瞬间 alpha=$back 不应低于淡出中点 $midOut", back >= midOut - EPS)
        // 继续推进淡入：单调不降。
        fader.update(FADE_IN + FADE_OUT / 2 + FADE_IN / 2, listOf("a"))
        val after = fader.alphaOf("a")
        assertTrue("复现后 alpha=$after 不应低于复现瞬间 $back", after >= back - EPS)
    }

    @Test
    fun `同一帧重复update不重置outStartMs两次alpha相同`() {
        val fader = SandboxLabelFader(fadeInMs = FADE_IN, fadeOutMs = FADE_OUT)
        fader.update(0L, listOf("a"))
        fader.update(FADE_IN, listOf("a"))
        fader.update(FADE_IN, emptyList())
        fader.update(FADE_IN + 40L, emptyList())
        val first = fader.alphaOf("a")
        // 同一时刻再调一次：outStartMs 不得被重置，alpha 必须相同。
        fader.update(FADE_IN + 40L, emptyList())
        val second = fader.alphaOf("a")
        assertNear(first, second)
    }

    @Test
    fun `nowMs倒退不产生负alpha`() {
        val fader = SandboxLabelFader(fadeInMs = FADE_IN, fadeOutMs = FADE_OUT)
        fader.update(0L, listOf("a"))
        fader.update(FADE_IN, listOf("a"))
        val forward = fader.alphaOf("a")
        // 时钟回退到更早时刻：保持当前 alpha，不产生负时间负 alpha。
        fader.update(50L, listOf("a"))
        val regressed = fader.alphaOf("a")
        assertTrue(regressed >= 0f)
        assertTrue(regressed <= 1f)
        assertFalse(regressed.isNaN())
        assertNear(forward, regressed)
    }

    @Test
    fun `fadeInMs为0按1ms处理不除零`() {
        val fader = SandboxLabelFader(fadeInMs = 0L, fadeOutMs = 0L)
        fader.update(0L, listOf("a"))
        fader.update(0L, listOf("a"))
        assertTrue(fader.alphaOf("a") in 0f..1f)
        // 归一化为 1ms：再推进 1ms 即淡入到底。
        fader.update(1L, listOf("a"))
        assertNear(1f, fader.alphaOf("a"))
    }

    @Test
    fun `超过MAX_LABELS的新id被忽略且不抛异常`() {
        val fader = SandboxLabelFader(fadeInMs = FADE_IN, fadeOutMs = FADE_OUT)
        val ids = (0..512).map { "id$it" }
        // 513 个 id 涌入：第 513 个被丢弃，不扩容、不抛异常。
        fader.update(0L, ids)
        // 推进到淡入结束再数：t=1ms 时 smoothstep≈9e-5 低于 alpha 阈值，此刻 activeCount 本就该是 0，
        // 原先在 1ms 处断言 512 属期望值算错（验收已抓）。
        fader.update(FADE_IN, ids)
        assertEquals(512, fader.activeCount())
        assertNear(0f, fader.alphaOf("id512"))
        assertTrue(fader.alphaOf("id0") in 0f..1f)
    }

    @Test
    fun `clear后activeCount为0`() {
        val fader = SandboxLabelFader(fadeInMs = FADE_IN, fadeOutMs = FADE_OUT)
        fader.update(0L, listOf("a", "b"))
        fader.update(16L, listOf("a", "b"))
        assertEquals(2, fader.activeCount())
        fader.clear()
        assertEquals(0, fader.activeCount())
        assertNear(0f, fader.alphaOf("a"))
        assertNear(0f, fader.alphaOf("b"))
    }

    @Test
    fun `forEachActive访问id数量等于activeCount`() {
        val fader = SandboxLabelFader(fadeInMs = FADE_IN, fadeOutMs = FADE_OUT)
        fader.update(0L, listOf("a", "b", "c"))
        fader.update(16L, listOf("a", "b", "c"))
        val seen = HashSet<String>()
        fader.forEachActive { id, _ -> seen.add(id) }
        assertEquals(fader.activeCount(), seen.size)
        assertEquals(3, seen.size)
    }

    @Test
    fun `随机时间序列下alpha恒在0到1闭区间`() {
        val fader = SandboxLabelFader(fadeInMs = FADE_IN, fadeOutMs = FADE_OUT)
        val random = Random(42L)
        var t = 0L
        repeat(300) {
            t += random.nextInt(40) - 10 // 含负增量，模拟异常时钟回退
            val visible = if (random.nextBoolean()) listOf("a") else emptyList()
            fader.update(t, visible)
            val alpha = fader.alphaOf("a")
            assertTrue("alpha=$alpha 应落在 [0,1]", alpha in 0f..1f)
            assertFalse(alpha.isNaN())
            assertTrue(alpha.isFinite())
        }
    }

    @Test
    fun `同一id反复进出100次后状态仍自洽`() {
        val fader = SandboxLabelFader(fadeInMs = FADE_IN, fadeOutMs = FADE_OUT)
        var t = 0L
        repeat(100) {
            t += 60L
            fader.update(t, listOf("a"))
            t += 60L
            fader.update(t, emptyList())
        }
        val alpha = fader.alphaOf("a")
        assertTrue(alpha in 0f..1f)
        assertFalse(alpha.isNaN())
        // 计数与可见判定自洽：alpha 可见则 count=1，否则 count=0。
        val expected = if (alpha > 0.001f) 1 else 0
        assertEquals(expected, fader.activeCount())
    }
}
