package io.legado.app.ui.main

/**
 * 键盘避让裁决器（纯函数，普通 JVM 单测可直接驱动）。
 *
 * 规则口径：
 *  - 键盘高度为 0 视为未弹出，直接 [KeyboardAvoidState.NoShiftRequired]；
 *  - 最小平移量 = 焦点底边 + 气口边距 - 键盘顶边（键盘顶边 = 可视窗高 - 键盘高）；
 *  - 差值 ≤ 0：焦点本就在键盘顶边之上，无需平移；
 *  - 差值在 [0, 上限] 内：按差值平移，未夹取；
 *  - 差值超过上限：先夹到上限并标记 [KeyboardAvoidState.Shifted.clamped]，
 *    夹取后仍残留遮挡则显式拒绝，带残余遮挡量，不静默截断；
 *  - 非法输入（负键盘高 / 非正窗高 / 负焦点底边 / 区间不可表示）一律
 *    [KeyboardAvoidState.Rejected]，不返 null、不默认值兜底。
 *
 * 输出确定：同一输入序列结果逐位一致，校验与裁决顺序固定，不依赖集合 hash 序。
 */
object KeyboardAvoider {

    /**
     * 纯函数裁决：按 [input] 的当前几何算出避让状态；不读平台窗口、不抛业务异常。
     *
     * @param input 当前可视窗 / 键盘 / 焦点 / 内容区几何
     * @param maxShiftPx 最大平移上限（抽象像素）；默认 [KEYBOARD_AVOID_MAX_SHIFT_PX]
     * @param marginPx 焦点底边与键盘顶边的气口（抽象像素）；默认 [KEYBOARD_AVOID_MARGIN_PX]
     */
    fun adjust(
        input: KeyboardAvoidInput,
        maxShiftPx: Int = KEYBOARD_AVOID_MAX_SHIFT_PX,
        marginPx: Int = KEYBOARD_AVOID_MARGIN_PX,
    ): KeyboardAvoidState {
        // 校验顺序固定：键盘高 → 窗高 → 焦点底边 → 内容区间 → 配置量；任一不过即拒绝。
        if (input.keyboardHeightPx < 0) {
            return KeyboardAvoidState.Rejected(KeyboardAvoidRejectReason.NEGATIVE_KEYBOARD_HEIGHT)
        }
        if (input.visibleWindowHeightPx <= 0) {
            return KeyboardAvoidState.Rejected(KeyboardAvoidRejectReason.NON_POSITIVE_VISIBLE_HEIGHT)
        }
        if (input.focusBottomYPx < 0) {
            return KeyboardAvoidState.Rejected(KeyboardAvoidRejectReason.NEGATIVE_FOCUS_BOTTOM)
        }
        if (input.contentTopYPx < 0 || input.focusBottomYPx < input.contentTopYPx) {
            return KeyboardAvoidState.Rejected(KeyboardAvoidRejectReason.CONTENT_RANGE_UNREPRESENTABLE)
        }
        if (maxShiftPx < 0 || marginPx < 0) {
            return KeyboardAvoidState.Rejected(KeyboardAvoidRejectReason.CONTENT_RANGE_UNREPRESENTABLE)
        }

        // 键盘未弹出：无需平移，也不产生回落之外的位移。
        if (input.keyboardHeightPx == 0) {
            return KeyboardAvoidState.NoShiftRequired
        }

        val keyboardTopYPx = input.visibleWindowHeightPx - input.keyboardHeightPx
        if (keyboardTopYPx < 0) {
            // 键盘高过整窗：键盘顶边落到窗顶之上，内容区间不可表示。
            return KeyboardAvoidState.Rejected(KeyboardAvoidRejectReason.CONTENT_RANGE_UNREPRESENTABLE)
        }

        val rawShiftPx = input.focusBottomYPx + marginPx - keyboardTopYPx
        if (rawShiftPx <= 0) {
            return KeyboardAvoidState.NoShiftRequired
        }

        if (rawShiftPx <= maxShiftPx) {
            return KeyboardAvoidState.Shifted(
                shiftPx = rawShiftPx,
                clamped = rawShiftPx == maxShiftPx,
            )
        }

        // 触顶夹取后仍有残余遮挡：显式拒绝并带残余量，禁止静默截断到上限就算解决。
        val residualOcclusionPx = rawShiftPx - maxShiftPx
        return KeyboardAvoidState.Rejected(
            reason = KeyboardAvoidRejectReason.STILL_OCCLUDED_AFTER_MAX,
            residualOcclusionPx = residualOcclusionPx,
        )
    }

    /**
     * 恢复：平移回落 0；连续调用幂等，第二次结果与第一次一致。
     */
    fun reset(): KeyboardAvoidState = KeyboardAvoidState.NoShiftRequired

    /**
     * 事件归约：[KeyboardAvoidEvent.Recompute] 走纯函数重算；
     * [KeyboardAvoidEvent.Reset] 回落 0。拒绝事件不改写既有配置，只产出新状态。
     */
    fun reduce(event: KeyboardAvoidEvent): KeyboardAvoidState = when (event) {
        is KeyboardAvoidEvent.Recompute -> adjust(event.input)
        KeyboardAvoidEvent.Reset -> reset()
    }

    /**
     * 状态摘要：把三态归一成 [KeyboardAvoidOutcome] 供宿主落日志与驱动视觉层。
     *
     * 非遮挡类拒绝分支平移量记 0；触顶仍遮挡分支平移量记上限值、遮挡标记为真。
     */
    fun outcomeOf(state: KeyboardAvoidState, maxShiftPx: Int = KEYBOARD_AVOID_MAX_SHIFT_PX): KeyboardAvoidOutcome =
        when (state) {
            is KeyboardAvoidState.NoShiftRequired -> KeyboardAvoidOutcome(
                shiftPx = 0,
                reachedMaxShift = false,
                focusStillOccluded = false,
            )

            is KeyboardAvoidState.Shifted -> KeyboardAvoidOutcome(
                shiftPx = state.shiftPx,
                reachedMaxShift = state.clamped,
                focusStillOccluded = false,
            )

            is KeyboardAvoidState.Rejected -> when (state.reason) {
                KeyboardAvoidRejectReason.STILL_OCCLUDED_AFTER_MAX -> KeyboardAvoidOutcome(
                    shiftPx = maxShiftPx,
                    reachedMaxShift = true,
                    focusStillOccluded = true,
                )

                else -> KeyboardAvoidOutcome(
                    shiftPx = 0,
                    reachedMaxShift = false,
                    focusStillOccluded = false,
                )
            }
        }
}
