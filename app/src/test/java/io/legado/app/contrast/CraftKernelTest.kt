package io.legado.app.contrast

import io.legado.app.contrast.craft.CraftKernel
import io.legado.app.contrast.craft.CraftMark
import io.legado.app.contrast.craft.CraftSpecs
import io.legado.app.contrast.craft.CraftStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * CraftKernel 不变量测试（对应 W1 差分测试的对照版精简版：不引旧 Host 类，只钉内核主干）。
 * 对照旧 Host 的差分证据在 work/wave1/W1-自检.md 与 CraftDiffTest。
 */
class CraftKernelTest {

    @Test
    fun alizarin_primary_then_secondary_triggers_flag_and_degrades() {
        val k = CraftKernel(CraftSpecs.Alizarin)
        assertEquals(CraftStage.Empty, k.stage)

        k.primary(0.5f)
        assertEquals(CraftStage.Ready, k.stage)
        assertEquals(CraftMark.Plain, k.lastMark)
        assertEquals(0.325f, k.snapshot().metric, 1e-4f)
        assertFalse(k.snapshot().flagActive)

        val s = k.secondary(0.8f)
        assertTrue(s.flagActive)
        assertEquals(0.605f, s.metric, 1e-4f)
        // 标记裁决序 FlagFirst：阈值标记先于钳制
        assertEquals(CraftMark.Flag, k.lastMark)
        // 闸门一旦命中过，stage 落到 Degraded（即使之后回落）
        assertEquals(CraftStage.Degraded, k.stage)
        assertEquals(1L, k.counts.flag)

        // 同参重复：幂等计 1；茜素红旧机命中幂等后不早退，标记仍为 Idempotent
        k.secondary(0.8f)
        assertEquals(CraftMark.Idempotent, k.lastMark)
        assertEquals(1L, k.counts.idempotent)
    }

    @Test
    fun alizarin_clamps_out_of_range_value() {
        val k = CraftKernel(CraftSpecs.Alizarin)
        val s = k.primary(2.0f)
        assertEquals(1.0f, s.a, 1e-4f)
        assertEquals(1L, k.counts.clamped)
        assertEquals(CraftMark.Clamped, k.lastMark)
        assertEquals(CraftStage.Degraded, k.stage)
    }

    @Test
    fun alizarin_nan_lands_in_failed_and_rejects_nothing() {
        val k = CraftKernel(CraftSpecs.Alizarin)
        k.primary(Float.NaN)
        assertEquals(CraftStage.Failed, k.stage)
        assertEquals(CraftMark.Invalid, k.lastMark)
        assertEquals(1L, k.counts.failed)
        // 茜素红 rejectAfterFailed=false：Failed 后再投常规事件仍被受理
        k.primary(0.4f)
        assertEquals(CraftStage.Failed, k.stage)
        assertTrue(k.lastMark != CraftMark.Rejected)
    }

    @Test
    fun antimony_rejects_secondary_before_primary_and_after_failed() {
        val k = CraftKernel(CraftSpecs.Antimony)
        // 未设第一参数先来第二参数 → 拒收
        k.secondary(500f)
        assertEquals(CraftMark.Rejected, k.lastMark)
        assertEquals(1L, k.counts.rejected)
        assertEquals(CraftStage.Empty, k.stage)

        k.primary(Float.NaN)
        assertEquals(CraftStage.Failed, k.stage)
        assertEquals(1L, k.counts.failed)

        // Failed 后非 Reset 事件一律拒收
        k.primary(10f)
        assertEquals(CraftMark.Rejected, k.lastMark)
        assertEquals(2L, k.counts.rejected)
    }

    @Test
    fun azurite_gate_requires_secondary_known() {
        val k = CraftKernel(CraftSpecs.Azurite)
        k.primary(50f)
        // 漂洗未设时，粉重再高也不得判返碱（石青旧机 gateRequiresSecondaryKnown）
        assertFalse(k.snapshot().flagActive)
        assertEquals(0L, k.counts.flag)

        k.secondary(1f)
        assertTrue(k.snapshot().flagActive)
        // 计数只落漂洗侧
        assertEquals(1L, k.counts.flag)
    }

    @Test
    fun spec_table_has_six_folded_rows_and_reset_keeps_stats() {
        assertEquals(6, CraftSpecs.all.size)
        val k = CraftKernel(CraftSpecs.Ashen)
        k.primary(0.5f)
        val events = k.counts.events
        k.reset()
        assertEquals(CraftStage.Empty, k.stage)
        assertEquals(CraftMark.Plain, k.lastMark)
        // Reset 也是被投递的事件，累计统计不清零
        assertEquals(events + 1, k.counts.events)
    }
}