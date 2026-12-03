package io.legado.app.ui.main

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WB192 键盘避让平移状态机单测（纯 JVM，只用 org.junit，不触 Android / Compose 运行时）。
 *
 * 覆盖口径：键盘 0 无需平移、轻微遮挡小幅平移、恰好不遮挡边界、触顶夹取、夹取后仍遮挡
 * 拒绝带残余量、负键盘高 / 非正窗高 / 负焦点底边 / 区间倒置 / 负内容顶边五条拒绝分支、
 * 恢复归零与幂等、平移量非负、重算变号不出现负平移、确定序、大样本抽样、边距生效、
 * 多次按键逐步平移、事件归约与摘要映射。
 */
class KeyboardAvoiderTest {

    private val windowH = 1000
    private val keyboardH = 300
    private val keyboardTopY = windowH - keyboardH

    private fun input(
        focusBottomY: Int,
        contentTopY: Int = 0,
        visibleWindowHeight: Int = windowH,
        keyboardHeight: Int = keyboardH,
    ) = KeyboardAvoidInput(
        visibleWindowHeightPx = visibleWindowHeight,
        keyboardHeightPx = keyboardHeight,
        focusBottomYPx = focusBottomY,
        contentTopYPx = contentTopY,
    )

    private fun shifted(state: KeyboardAvoidState): KeyboardAvoidState.Shifted {
        assertTrue("应进入已平移：$state", state is KeyboardAvoidState.Shifted)
        return state as KeyboardAvoidState.Shifted
    }

    private fun rejected(
        state: KeyboardAvoidState,
        reason: KeyboardAvoidRejectReason,
    ): KeyboardAvoidState.Rejected {
        assertTrue("应被拒绝：$state", state is KeyboardAvoidState.Rejected)
        val rejected = state as KeyboardAvoidState.Rejected
        assertEquals(reason, rejected.reason)
        return rejected
    }

    // ─────────────────────────── 主路径与边界 ───────────────────────────

    @Test
    fun `keyboard height zero needs no shift`() {
        val state = KeyboardAvoider.adjust(input(focusBottomY = 900, keyboardHeight = 0))
        assertTrue(state is KeyboardAvoidState.NoShiftRequired)
    }

    @Test
    fun `slight occlusion shifts up by minimal gap`() {
        // 焦点底边 760，键盘顶边 700，气口 12：差值 760 + 12 - 700 = 72。
        val state = shifted(KeyboardAvoider.adjust(input(focusBottomY = 760)))
        assertEquals(72, state.shiftPx)
        assertFalse(state.clamped)
    }

    @Test
    fun `focus exactly at keyboard top plus margin needs no shift`() {
        // 焦点底边 688：688 + 12 - 700 = 0，恰好不遮挡，边界两侧都应无需平移。
        val onLine = KeyboardAvoider.adjust(input(focusBottomY = 688))
        val above = KeyboardAvoider.adjust(input(focusBottomY = 680))
        assertTrue(onLine is KeyboardAvoidState.NoShiftRequired)
        assertTrue(above is KeyboardAvoidState.NoShiftRequired)
    }

    @Test
    fun `shift equal to max ceiling returns shifted clamped`() {
        // 上限 100：焦点底边 788，788 + 12 - 700 = 100，触顶但恰好不残留遮挡。
        val state = shifted(
            KeyboardAvoider.adjust(input(focusBottomY = 788), maxShiftPx = 100),
        )
        assertEquals(100, state.shiftPx)
        assertTrue(state.clamped)
    }

    @Test
    fun `shift beyond max rejects with residual occlusion`() {
        // 上限 100：焦点底边 800，原始差值 112，夹到 100 后残留 12。
        val state = rejected(
            KeyboardAvoider.adjust(input(focusBottomY = 800), maxShiftPx = 100),
            KeyboardAvoidRejectReason.STILL_OCCLUDED_AFTER_MAX,
        )
        assertEquals(12, state.residualOcclusionPx)
    }

    // ─────────────────────────── 拒绝分支 ───────────────────────────

    @Test
    fun `negative keyboard height rejected`() {
        rejected(
            KeyboardAvoider.adjust(input(focusBottomY = 760, keyboardHeight = -10)),
            KeyboardAvoidRejectReason.NEGATIVE_KEYBOARD_HEIGHT,
        )
    }

    @Test
    fun `zero visible window height rejected`() {
        rejected(
            KeyboardAvoider.adjust(input(focusBottomY = 760, visibleWindowHeight = 0)),
            KeyboardAvoidRejectReason.NON_POSITIVE_VISIBLE_HEIGHT,
        )
    }

    @Test
    fun `negative visible window height rejected`() {
        rejected(
            KeyboardAvoider.adjust(input(focusBottomY = 760, visibleWindowHeight = -50)),
            KeyboardAvoidRejectReason.NON_POSITIVE_VISIBLE_HEIGHT,
        )
    }

    @Test
    fun `negative focus bottom rejected`() {
        rejected(
            KeyboardAvoider.adjust(input(focusBottomY = -1)),
            KeyboardAvoidRejectReason.NEGATIVE_FOCUS_BOTTOM,
        )
    }

    @Test
    fun `inverted content range rejected`() {
        // 内容顶边 800 高于焦点底边 760，区间倒置不可表示。
        rejected(
            KeyboardAvoider.adjust(input(focusBottomY = 760, contentTopY = 800)),
            KeyboardAvoidRejectReason.CONTENT_RANGE_UNREPRESENTABLE,
        )
    }

    @Test
    fun `negative content top rejected`() {
        rejected(
            KeyboardAvoider.adjust(input(focusBottomY = 760, contentTopY = -5)),
            KeyboardAvoidRejectReason.CONTENT_RANGE_UNREPRESENTABLE,
        )
    }

    @Test
    fun `invalid reject branches carry zero residual occlusion`() {
        val cases = listOf(
            input(focusBottomY = -1),
            input(focusBottomY = 760, visibleWindowHeight = 0),
            input(focusBottomY = 760, keyboardHeight = -10),
            input(focusBottomY = 760, contentTopY = 800),
        )
        cases.forEach { case ->
            val state = KeyboardAvoider.adjust(case)
            assertTrue(state is KeyboardAvoidState.Rejected)
            assertEquals(0, (state as KeyboardAvoidState.Rejected).residualOcclusionPx)
        }
    }

    // ─────────────────────────── 恢复与幂等 ───────────────────────────

    @Test
    fun `reset falls back to zero shift`() {
        KeyboardAvoider.adjust(input(focusBottomY = 760))
        val reset = KeyboardAvoider.reset()
        assertTrue(reset is KeyboardAvoidState.NoShiftRequired)
        assertEquals(0, KeyboardAvoider.outcomeOf(reset).shiftPx)
    }

    @Test
    fun `reset is idempotent`() {
        val first = KeyboardAvoider.reset()
        val second = KeyboardAvoider.reset()
        assertEquals(first, second)
        assertTrue(first is KeyboardAvoidState.NoShiftRequired)
    }

    @Test
    fun `reduce reset event falls back to zero`() {
        val state = KeyboardAvoider.reduce(KeyboardAvoidEvent.Reset)
        assertTrue(state is KeyboardAvoidState.NoShiftRequired)
    }

    // ─────────────────────────── 不变量 ───────────────────────────

    @Test
    fun `shift amount is never negative`() {
        for (focusBottom in 0..1000 step 37) {
            val state = KeyboardAvoider.adjust(input(focusBottomY = focusBottom))
            when (state) {
                is KeyboardAvoidState.Shifted -> assertTrue(state.shiftPx >= 0)
                is KeyboardAvoidState.Rejected ->
                    assertTrue(state.residualOcclusionPx >= 0)
                is KeyboardAvoidState.NoShiftRequired -> Unit
            }
        }
    }

    @Test
    fun `recompute after focus moves up never yields negative shift`() {
        val lowered = shifted(KeyboardAvoider.adjust(input(focusBottomY = 760)))
        assertEquals(72, lowered.shiftPx)

        // 焦点上移到键盘顶边之上：重算变号，结果不得回流出负平移量。
        val raised = KeyboardAvoider.adjust(input(focusBottomY = 600))
        assertTrue(raised is KeyboardAvoidState.NoShiftRequired)
        assertEquals(0, KeyboardAvoider.outcomeOf(raised).shiftPx)
    }

    @Test
    fun `same input yields deterministic equal result`() {
        val first = KeyboardAvoider.adjust(input(focusBottomY = 760))
        val second = KeyboardAvoider.adjust(input(focusBottomY = 760))
        assertEquals(first, second)
    }

    @Test
    fun `event order does not affect outcome`() {
        val a = input(focusBottomY = 760)
        val b = input(focusBottomY = 640)

        val firstA = KeyboardAvoider.adjust(a)
        val thenB = KeyboardAvoider.adjust(b)
        val firstB = KeyboardAvoider.adjust(b)
        val thenA = KeyboardAvoider.adjust(a)

        assertEquals(firstA, thenA)
        assertEquals(thenB, firstB)
    }

    @Test
    fun `large sample sampling keeps invariants`() {
        var sampledShifted = 0
        var sampledRejected = 0
        for (window in 400..1200 step 137) {
            for (keyboard in 0..500 step 113) {
                for (focus in -20..window step 97) {
                    val state = KeyboardAvoider.adjust(
                        KeyboardAvoidInput(
                            visibleWindowHeightPx = window,
                            keyboardHeightPx = keyboard,
                            focusBottomYPx = focus,
                            contentTopYPx = 0,
                        ),
                    )
                    when (state) {
                        is KeyboardAvoidState.Shifted -> {
                            assertTrue(state.shiftPx >= 0)
                            sampledShifted++
                        }

                        is KeyboardAvoidState.Rejected -> {
                            assertTrue(state.reason != null)
                            assertTrue(state.residualOcclusionPx >= 0)
                            sampledRejected++
                        }

                        is KeyboardAvoidState.NoShiftRequired -> Unit
                    }
                }
            }
        }
        assertTrue("样本应覆盖已平移分支", sampledShifted > 0)
        assertTrue("样本应覆盖拒绝分支", sampledRejected > 0)
    }

    // ─────────────────────────── 边距与逐步平移 ───────────────────────────

    @Test
    fun `wider margin widens required shift by the delta`() {
        const val narrow = 12
        const val wide = 24
        val narrowState = shifted(
            KeyboardAvoider.adjust(input(focusBottomY = 760), marginPx = narrow),
        )
        val wideState = shifted(
            KeyboardAvoider.adjust(input(focusBottomY = 760), marginPx = wide),
        )
        assertEquals(72, narrowState.shiftPx)
        assertEquals(84, wideState.shiftPx)
        assertEquals(wide - narrow, wideState.shiftPx - narrowState.shiftPx)
    }

    @Test
    fun `repeated recompute steps shift up gradually then reset to zero`() {
        val stepOne = shifted(KeyboardAvoider.adjust(input(focusBottomY = 720)))
        val stepTwo = shifted(KeyboardAvoider.adjust(input(focusBottomY = 740)))
        val stepThree = shifted(KeyboardAvoider.adjust(input(focusBottomY = 760)))

        assertEquals(32, stepOne.shiftPx)
        assertEquals(52, stepTwo.shiftPx)
        assertEquals(72, stepThree.shiftPx)
        assertTrue(stepTwo.shiftPx > stepOne.shiftPx)
        assertTrue(stepThree.shiftPx > stepTwo.shiftPx)

        val reset = KeyboardAvoider.reduce(KeyboardAvoidEvent.Reset)
        assertTrue(reset is KeyboardAvoidState.NoShiftRequired)
        assertEquals(0, KeyboardAvoider.outcomeOf(reset).shiftPx)
    }

    @Test
    fun `outcome maps shifted and still-occluded states correctly`() {
        val shifted = shifted(
            KeyboardAvoider.adjust(input(focusBottomY = 788), maxShiftPx = 100),
        )
        val shiftedOutcome = KeyboardAvoider.outcomeOf(shifted, maxShiftPx = 100)
        assertEquals(100, shiftedOutcome.shiftPx)
        assertTrue(shiftedOutcome.reachedMaxShift)
        assertFalse(shiftedOutcome.focusStillOccluded)

        val occluded = rejected(
            KeyboardAvoider.adjust(input(focusBottomY = 800), maxShiftPx = 100),
            KeyboardAvoidRejectReason.STILL_OCCLUDED_AFTER_MAX,
        )
        val occludedOutcome = KeyboardAvoider.outcomeOf(occluded, maxShiftPx = 100)
        assertEquals(100, occludedOutcome.shiftPx)
        assertTrue(occludedOutcome.reachedMaxShift)
        assertTrue(occludedOutcome.focusStillOccluded)
    }
}
