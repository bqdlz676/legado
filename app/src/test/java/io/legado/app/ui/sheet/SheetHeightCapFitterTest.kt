package io.legado.app.ui.sheet

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 高度上限夹取与键盘避让裁定器单测：主路径贴合 / 夹取 / 避让重算，六类拒绝边界，
 * 临界帧严格比较，状态机相位迁移与常数锚点。纯 JVM，不引平台 / 视图类型；
 * 断言既断结论类型也断原因码与高度取值。
 */
class SheetHeightCapFitterTest {

    private fun request(
        viewport: Float = 1000f,
        content: Float = 500f,
        keyboard: Float = 0f,
        fraction: Float = SheetHeightCapTokens.MAX_HEIGHT_FRACTION,
    ) = SheetHeightCapRequest(
        viewportHeightPx = viewport,
        contentHeightPx = content,
        keyboardHeightPx = keyboard,
        capFraction = fraction,
    )

    private fun fitted(result: SheetHeightCapOutcome): SheetHeightCapOutcome.Fitted =
        result as SheetHeightCapOutcome.Fitted

    private fun rejected(result: SheetHeightCapOutcome): SheetHeightCapOutcome.Rejected =
        result as SheetHeightCapOutcome.Rejected

    // ---- 拒绝边界：视口高 ----

    /** 视口高为零：几何非法，拒绝出高度。 */
    @Test
    fun `viewport zero rejects`() {
        val result = rejected(SheetHeightCapFitter.fit(request(viewport = 0f)))
        assertEquals(SheetHeightCapRejectReason.VIEWPORT_HEIGHT_INVALID, result.reason)
    }

    /** 视口高为负：几何非法。 */
    @Test
    fun `viewport negative rejects`() {
        val result = rejected(SheetHeightCapFitter.fit(request(viewport = -50f)))
        assertEquals(SheetHeightCapRejectReason.VIEWPORT_HEIGHT_INVALID, result.reason)
    }

    /** 视口高为 NaN：非有限，几何非法。 */
    @Test
    fun `viewport nan rejects`() {
        val result = rejected(SheetHeightCapFitter.fit(request(viewport = Float.NaN)))
        assertEquals(SheetHeightCapRejectReason.VIEWPORT_HEIGHT_INVALID, result.reason)
    }

    // ---- 拒绝边界：内容高 ----

    /** 内容高为零：无内容可贴，拒绝。 */
    @Test
    fun `content zero rejects`() {
        val result = rejected(SheetHeightCapFitter.fit(request(content = 0f)))
        assertEquals(SheetHeightCapRejectReason.CONTENT_HEIGHT_INVALID, result.reason)
    }

    /** 内容高为负：非法帧。 */
    @Test
    fun `content negative rejects`() {
        val result = rejected(SheetHeightCapFitter.fit(request(content = -10f)))
        assertEquals(SheetHeightCapRejectReason.CONTENT_HEIGHT_INVALID, result.reason)
    }

    /** 内容高为 NaN：非有限，拒绝。 */
    @Test
    fun `content nan rejects`() {
        val result = rejected(SheetHeightCapFitter.fit(request(content = Float.NaN)))
        assertEquals(SheetHeightCapRejectReason.CONTENT_HEIGHT_INVALID, result.reason)
    }

    // ---- 拒绝边界：键盘高 ----

    /** 键盘高为负：遮挡高度不可能小于 0。 */
    @Test
    fun `keyboard negative rejects`() {
        val result = rejected(SheetHeightCapFitter.fit(request(keyboard = -10f)))
        assertEquals(SheetHeightCapRejectReason.KEYBOARD_HEIGHT_NEGATIVE, result.reason)
    }

    /** 键盘高为 NaN：非有限，按负向非法处理。 */
    @Test
    fun `keyboard nan rejects`() {
        val result = rejected(SheetHeightCapFitter.fit(request(keyboard = Float.NaN)))
        assertEquals(SheetHeightCapRejectReason.KEYBOARD_HEIGHT_NEGATIVE, result.reason)
    }

    /** 键盘高于视口：可用高度被顶穿，拒绝。 */
    @Test
    fun `keyboard exceeds viewport rejects`() {
        val result = rejected(SheetHeightCapFitter.fit(request(keyboard = 1200f)))
        assertEquals(SheetHeightCapRejectReason.KEYBOARD_EXCEEDS_VIEWPORT, result.reason)
    }

    // ---- 拒绝边界：比例上限 ----

    /** 比例上限 > 1：越界拒绝。 */
    @Test
    fun `fraction above one rejects`() {
        val result = rejected(SheetHeightCapFitter.fit(request(fraction = 1.2f)))
        assertEquals(SheetHeightCapRejectReason.CAP_FRACTION_OUT_OF_RANGE, result.reason)
    }

    /** 比例上限为零：夹不出非零高度，越界拒绝。 */
    @Test
    fun `fraction zero rejects`() {
        val result = rejected(SheetHeightCapFitter.fit(request(fraction = 0f)))
        assertEquals(SheetHeightCapRejectReason.CAP_FRACTION_OUT_OF_RANGE, result.reason)
    }

    /** 比例上限为负：越界拒绝。 */
    @Test
    fun `fraction negative rejects`() {
        val result = rejected(SheetHeightCapFitter.fit(request(fraction = -0.1f)))
        assertEquals(SheetHeightCapRejectReason.CAP_FRACTION_OUT_OF_RANGE, result.reason)
    }

    // ---- 合法主路径 ----

    /** 内容低于上限：贴合内容高贴底，未避让键盘。 */
    @Test
    fun `content below cap hugs content`() {
        val result = fitted(SheetHeightCapFitter.fit(request(content = 500f)))
        assertTrue(result.contentHugged)
        assertFalse(result.keyboardAvoided)
        assertEquals(500f, result.fittedHeightPx, 1e-6f)
        assertEquals(600f, result.capHeightPx, 1e-6f)
        assertEquals(1000f, result.availableHeightPx, 1e-6f)
    }

    /** 内容高于上限：压在上限高内滚动，不贴合内容。 */
    @Test
    fun `content above cap clamps to cap`() {
        val result = fitted(SheetHeightCapFitter.fit(request(content = 700f)))
        assertFalse(result.contentHugged)
        assertEquals(600f, result.fittedHeightPx, 1e-6f)
    }

    /** 内容恰等于上限：合法临界帧，走贴合分支，不拒绝、不超上限。 */
    @Test
    fun `content at cap hugs without reject`() {
        val result = fitted(SheetHeightCapFitter.fit(request(content = 600f)))
        assertTrue(result.contentHugged)
        assertEquals(600f, result.fittedHeightPx, 1e-6f)
    }

    /** 键盘弹出：可用高与上限高按避让后高度重算，标记已避让。 */
    @Test
    fun `keyboard avoided recomputes available height`() {
        val result = fitted(SheetHeightCapFitter.fit(request(keyboard = 200f, content = 300f)))
        assertTrue(result.keyboardAvoided)
        assertEquals(800f, result.availableHeightPx, 1e-6f)
        assertEquals(480f, result.capHeightPx, 1e-6f)
        assertEquals(300f, result.fittedHeightPx, 1e-6f)
    }

    /** 键盘未弹出：可用高等于视口高，未避让标记为 false。 */
    @Test
    fun `no keyboard keeps viewport available`() {
        val result = fitted(SheetHeightCapFitter.fit(request()))
        assertFalse(result.keyboardAvoided)
        assertEquals(1000f, result.availableHeightPx, 1e-6f)
    }

    /** 比例上限取 1.0：合法，上限高等于可用高。 */
    @Test
    fun `fraction one accepted`() {
        val result = fitted(SheetHeightCapFitter.fit(request(content = 900f, fraction = 1f)))
        assertEquals(1000f, result.capHeightPx, 1e-6f)
        assertEquals(900f, result.fittedHeightPx, 1e-6f)
    }

    /** 多组输入：最终高度永不超过避让后可用高度。 */
    @Test
    fun `fitted never exceeds available height`() {
        val cases = listOf(
            Triple(1000f, 0f, 500f),
            Triple(1000f, 200f, 700f),
            Triple(800f, 300f, 400f),
            Triple(1200f, 100f, 1100f),
        )
        for ((viewport, keyboard, content) in cases) {
            val result = fitted(
                SheetHeightCapFitter.fit(request(viewport = viewport, keyboard = keyboard, content = content))
            )
            assertTrue(result.fittedHeightPx <= result.availableHeightPx + 1e-6f)
            assertTrue(result.capHeightPx <= result.availableHeightPx + 1e-6f)
        }
    }

    /** 纯函数确定性：同一请求两次裁定逐字段一致。 */
    @Test
    fun `fitter is deterministic`() {
        val req = request(keyboard = 150f, content = 420f)
        val first = fitted(SheetHeightCapFitter.fit(req))
        val second = fitted(SheetHeightCapFitter.fit(req))
        assertEquals(first.availableHeightPx, second.availableHeightPx, 1e-9f)
        assertEquals(first.capHeightPx, second.capHeightPx, 1e-9f)
        assertEquals(first.fittedHeightPx, second.fittedHeightPx, 1e-9f)
        assertEquals(first.contentHugged, second.contentHugged)
        assertEquals(first.keyboardAvoided, second.keyboardAvoided)
    }

    // ---- 状态机相位 ----

    /** 合法帧后相位落 FITTED，无残留拒绝原因。 */
    @Test
    fun `machine fits transitions to fitted`() {
        val machine = SheetHeightCapStateMachine()
        machine.fit(request())
        assertEquals(SheetHeightCapPhase.FITTED, machine.phase)
        assertEquals(null, machine.lastRejectReason)
    }

    /** 拒绝帧相位落 REJECTED，并保留拒绝原因码。 */
    @Test
    fun `machine reject transitions to rejected and keeps reason`() {
        val machine = SheetHeightCapStateMachine()
        machine.fit(request(content = 0f))
        assertEquals(SheetHeightCapPhase.REJECTED, machine.phase)
        assertEquals(SheetHeightCapRejectReason.CONTENT_HEIGHT_INVALID, machine.lastRejectReason)
    }

    /** 拒绝帧后再给合法帧：相位回到 FITTED，拒绝原因清空。 */
    @Test
    fun `recover after reject returns to fitted`() {
        val machine = SheetHeightCapStateMachine()
        machine.fit(request(keyboard = 9999f))
        assertEquals(SheetHeightCapPhase.REJECTED, machine.phase)
        machine.fit(request())
        assertEquals(SheetHeightCapPhase.FITTED, machine.phase)
        assertEquals(null, machine.lastRejectReason)
    }

    /** 拒绝结论留痕原始视口高，不参与夹取计算。 */
    @Test
    fun `rejected keeps raw viewport trace`() {
        val result = rejected(SheetHeightCapFitter.fit(request(viewport = 250f, keyboard = 400f)))
        assertEquals(SheetHeightCapRejectReason.KEYBOARD_EXCEEDS_VIEWPORT, result.reason)
        assertEquals(250f, result.rawViewportPx, 1e-9f)
    }

    // ---- 常数锚点 ----

    /** 常数锚点取值：上限比例 0.60f、容差 1e-6f，且比例落在 (0,1]。 */
    @Test
    fun `token constants match anchors`() {
        assertEquals(0.60f, SheetHeightCapTokens.MAX_HEIGHT_FRACTION, 1e-9f)
        assertEquals(1e-6f, SheetHeightCapTokens.COMPARE_EPSILON, 1e-12f)
        assertTrue(SheetHeightCapTokens.MAX_HEIGHT_FRACTION > 0f)
        assertTrue(SheetHeightCapTokens.MAX_HEIGHT_FRACTION <= 1f)
    }
}
