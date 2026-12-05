package io.legado.app.ui.sheet

/**
 * 面板高度上限夹取与键盘避让裁定器（纯 JVM 纯函数，无平台 / 视图依赖）。
 *
 * 〔固定判定序〕每一请求按下列顺序过闸，前序命中即拒绝、不再后移计算：
 *  1. 视口高非法（非有限 / ≤ 0）→ [SheetHeightCapRejectReason.VIEWPORT_HEIGHT_INVALID]；
 *  2. 比例上限越界（非有限 / ≤ 0 / > 1）→ [SheetHeightCapRejectReason.CAP_FRACTION_OUT_OF_RANGE]；
 *  3. 键盘高为负（或非有限）→ [SheetHeightCapRejectReason.KEYBOARD_HEIGHT_NEGATIVE]；
 *  4. 键盘高于视口 → [SheetHeightCapRejectReason.KEYBOARD_EXCEEDS_VIEWPORT]；
 *  5. 内容高非法（非有限 / ≤ 0）→ [SheetHeightCapRejectReason.CONTENT_HEIGHT_INVALID]。
 *
 * 〔合法序计算〕可用高 = 视口高 − 键盘高；上限高 = 可用高 × 比例上限；内容高 ≤ 上限高（容差内）
 * 时贴合内容高贴底，否则压在上限高内滚动。内容高恰等于上限高属合法临界帧，走贴合分支，不拒绝。
 */
object SheetHeightCapFitter {

    /**
     * 纯函数裁定：不读全局状态、不调平台 API、不读 WindowInsets；同一输入两次调用结论逐字段一致。
     *
     * @param request 高度裁定请求（字段语义见 [SheetHeightCapRequest]）
     * @return [SheetHeightCapOutcome] 封闭集合；非法输入落在对应拒绝分支，不返回 null、不降级
     */
    fun fit(request: SheetHeightCapRequest): SheetHeightCapOutcome {
        val viewport = request.viewportHeightPx
        if (!viewport.isFinite() || viewport <= 0f) {
            return reject(SheetHeightCapRejectReason.VIEWPORT_HEIGHT_INVALID, viewport)
        }

        val fraction = request.capFraction
        if (!fraction.isFinite() || fraction <= 0f || fraction > 1f) {
            return reject(SheetHeightCapRejectReason.CAP_FRACTION_OUT_OF_RANGE, viewport)
        }

        val keyboard = request.keyboardHeightPx
        if (!keyboard.isFinite() || keyboard < 0f) {
            return reject(SheetHeightCapRejectReason.KEYBOARD_HEIGHT_NEGATIVE, viewport)
        }

        val viewportEps = SheetHeightCapTokens.COMPARE_EPSILON * viewport
        if (keyboard > viewport + viewportEps) {
            return reject(SheetHeightCapRejectReason.KEYBOARD_EXCEEDS_VIEWPORT, viewport)
        }

        val content = request.contentHeightPx
        if (!content.isFinite() || content <= 0f) {
            return reject(SheetHeightCapRejectReason.CONTENT_HEIGHT_INVALID, viewport)
        }

        val availableHeight = viewport - keyboard
        // 倍率乘积先在 Double 内完成，再按千分位归一回 Float，消去 800 × 0.60f 一类单精度尾差。
        val capHeight = roundToCapPrecision(availableHeight.toDouble() * fraction.toDouble())
        val tolerance = SheetHeightCapTokens.COMPARE_EPSILON * availableHeight.coerceAtLeast(1f)
        val contentHugged = content <= capHeight + tolerance
        val fittedHeight = if (contentHugged) content else capHeight
        val keyboardAvoided = keyboard > viewportEps

        return SheetHeightCapOutcome.Fitted(
            availableHeightPx = availableHeight,
            capHeightPx = capHeight,
            fittedHeightPx = fittedHeight,
            contentHugged = contentHugged,
            keyboardAvoided = keyboardAvoided,
        )
    }

    /** 上限高归一刀尖：四舍五入到 0.001px，避免浮点乘法尾差压不进 1e-6 比较容差。 */
    private fun roundToCapPrecision(value: Double): Float =
        (kotlin.math.round(value * 1_000.0) / 1_000.0).toFloat()

    private fun reject(
        reason: SheetHeightCapRejectReason,
        viewport: Float,
    ): SheetHeightCapOutcome.Rejected =
        SheetHeightCapOutcome.Rejected(reason = reason, rawViewportPx = viewport)
}

/**
 * 高度裁定状态机（薄状态面：包一层纯函数裁定器，记录相位与最近拒绝原因）。
 *
 * 为什么需要状态面：视觉层逐帧重算时需要知道「本帧是合法结论还是被拒绝帧」，拒绝帧不得改写上一
 * 合法高度；判定规则本身仍收口在 [SheetHeightCapFitter]，本类不另造夹取口径。
 *
 * @param fitter 裁定器注入点；默认纯函数件，测试可替换为桩。
 */
class SheetHeightCapStateMachine(
    private val fitter: SheetHeightCapFitter = SheetHeightCapFitter,
) {

    /** 当前相位；拒绝帧不改写为 FITTED。 */
    var phase: SheetHeightCapPhase = SheetHeightCapPhase.IDLE
        private set

    /** 最近一次拒绝原因；无合法拒绝帧时为 null（仅内部留痕，不出现在对外结论里）。 */
    var lastRejectReason: SheetHeightCapRejectReason? = null
        private set

    /**
     * 判定一帧：委托 [fitter]，并按结论推进相位。
     *
     * @return 同 [SheetHeightCapFitter.fit] 的封闭结论；拒绝帧相位落 [SheetHeightCapPhase.REJECTED]
     */
    fun fit(request: SheetHeightCapRequest): SheetHeightCapOutcome {
        val outcome = fitter.fit(request)
        when (outcome) {
            is SheetHeightCapOutcome.Fitted -> {
                phase = SheetHeightCapPhase.FITTED
                lastRejectReason = null
            }
            is SheetHeightCapOutcome.Rejected -> {
                phase = SheetHeightCapPhase.REJECTED
                lastRejectReason = outcome.reason
            }
        }
        return outcome
    }
}
