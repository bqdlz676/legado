package io.legado.app.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [SfxPlaybackWiring] 接线诊断只读口 · 纯 JVM 单测（T-07）。
 *
 * 把守口径：
 * ① 未接线状态下 [SfxPlaybackWiring.isWired] 为 false，[SfxPlaybackWiring.diagnostics]
 *    文案含「未接线」；
 * ② `diagnostics()` 是只读口：连续调用三次文案不变，且不触发接线 / 建池，
 *    `isWired()` 始终保持 false。
 *
 * 边界：`diagnostics()` 的已接线分支会读 `SfxPlaybackEntry`（依赖 Android 铃声态 / 三态
 * 持久化），纯 JVM 下不可调用；本批只覆盖未接线分支，已接线分支归真机 / 仪器化测试范围。
 * 不为凑覆盖率去 mock Android。
 *
 * 用例前提：`SfxPlaybackWiring` 是进程级 `object`，`wired` 一旦被置真本类两条用例即失效。
 * 当前同 JVM 内没有别的用例调 `ensure()`（它需要 Context），故前提成立；
 * 若日后有人加了会接线的新用例，必须给它 `resetForTest()` 或把本类挪进独立 JVM 分组 —— 不要靠删断言让红变绿。
 */
class SfxPlaybackWiringDiagnosticsTest {

    @Test
    fun `未接线状态下 isWired 为 false 且诊断文案标注未接线`() {
        assertFalse("初始未接线", SfxPlaybackWiring.isWired())

        val diagnostics = SfxPlaybackWiring.diagnostics()
        assertTrue("诊断文案必须标注未接线: $diagnostics", diagnostics.contains("未接线"))
        assertFalse("未接线文案不得串入已接线口径: $diagnostics", diagnostics.contains("已接线"))
    }

    @Test
    fun `diagnostics 连续三次只读，文案不变且不改变接线状态`() {
        assertFalse("调用诊断前处于未接线", SfxPlaybackWiring.isWired())

        val first = SfxPlaybackWiring.diagnostics()
        val second = SfxPlaybackWiring.diagnostics()
        val third = SfxPlaybackWiring.diagnostics()

        assertEquals("连续调用诊断文案必须稳定一致", first, second)
        assertEquals("连续调用诊断文案必须稳定一致", second, third)
        assertFalse("只读诊断不得触发接线 / 建池", SfxPlaybackWiring.isWired())
    }
}
