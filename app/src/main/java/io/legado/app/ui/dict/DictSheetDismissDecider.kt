package io.legado.app.ui.dict

/**
 * 词典面板下拉手势关闭 / 回弹判决纯函数（[DictSheetDismissState] 二态 ×
 * [DictSheetDismissEvent.ReleaseGesture] 一类）。
 *
 * 为什么存在：把「松手一刻按位移与速度判关闭还是回弹」的规则从 ViewModel / 宿主层抽成
 * 无状态纯函数：同一输入两次调用结论逐字段一致；不联网、不读时钟、不持有可变状态，可在
 * 单测里逐分支推演。非法输入一律显式拒绝（带原因码与度量），不抛异常、不静默兜底回弹。
 *
 * 〔判决口径〕
 * - 速度优先于位移：抬手速度严格大于 [DictSheetDismissPolicy.VELOCITY_LOWER_PX_PER_SEC]
 *   即判关闭，位移不足也算（快速轻推也关闭）；
 * - 慢推过线：速度未达下限，位移 / 面板高度 ≥ [DictSheetDismissPolicy.DISMISS_RATIO]
 *   判关闭；
 * - 慢推不足阈值：按上一次定格位置回弹到顶档或中间档；
 * - 方向冲突且双低：位移与速度异号、位移比例与速度均低于阈值，显式拒绝，不静默判回弹；
 * - 输出确定、幂等：不依赖集合遍历序或 hash 序，同输入必得同状态。
 *
 * 〔分工〕本件只算判决去向，不采样手势、不碰 MotionEvent；位移与速度的采样归上层宿主层。
 */
object DictSheetDismissDecider {

    /**
     * 判决入口：纯函数，返回判决状态；不修改入参快照对象。
     *
     * @param gesture 松手一刻输入快照
     * @return [DictSheetDismissState.Decided] 已判决去向，或 [DictSheetDismissState.Rejected] 拒绝态
     */
    fun decide(gesture: DictSheetDismissGesture): DictSheetDismissState {
        val panelHeight = gesture.panelHeightPx
        val displacement = gesture.displacementPx
        val velocity = gesture.liftVelocityPxPerSec

        if (panelHeight <= 0) {
            return reject(
                gesture,
                DictSheetDismissReasonCode.HEIGHT_NON_POSITIVE,
                "面板高度 $panelHeight px 非正，无法换算位移比例",
            )
        }
        if (displacement > panelHeight) {
            return reject(
                gesture,
                DictSheetDismissReasonCode.DISPLACEMENT_OUT_OF_RANGE,
                "累计位移 $displacement px 超过面板高度 $panelHeight px",
            )
        }
        if (velocity < 0) {
            return reject(
                gesture,
                DictSheetDismissReasonCode.VELOCITY_NEGATIVE,
                "抬手速度 $velocity px/s 为负，速度域约定向下为正",
            )
        }
        if (velocity > DictSheetDismissPolicy.VELOCITY_UPPER_PX_PER_SEC) {
            return reject(
                gesture,
                DictSheetDismissReasonCode.VELOCITY_OUT_OF_RANGE,
                "抬手速度 $velocity px/s 超上限 ${DictSheetDismissPolicy.VELOCITY_UPPER_PX_PER_SEC} px/s，按读数饱和拒绝",
            )
        }
        if (gesture.middleHeightPx <= 0 || gesture.middleHeightPx >= panelHeight) {
            return reject(
                gesture,
                DictSheetDismissReasonCode.MIDDLE_HEIGHT_OUT_OF_RANGE,
                "中间高度 ${gesture.middleHeightPx} px 不在 (0, $panelHeight px) 合法开区间内",
            )
        }

        val displacementRatio = displacement / panelHeight
        val conflict = displacement * velocity < 0.0 &&
            displacementRatio < DictSheetDismissPolicy.DISMISS_RATIO &&
            velocity < DictSheetDismissPolicy.VELOCITY_LOWER_PX_PER_SEC
        if (conflict) {
            return reject(
                gesture,
                DictSheetDismissReasonCode.DIRECTION_CONFLICT_LOW_BOTH,
                "位移 ${displacement} px 与速度 ${velocity} px/s 方向冲突且双低" +
                    "（比例 $displacementRatio < ${DictSheetDismissPolicy.DISMISS_RATIO}，" +
                    "速度 < ${DictSheetDismissPolicy.VELOCITY_LOWER_PX_PER_SEC} px/s）",
            )
        }

        // 速度优先：快甩即便位移不足也关闭；判据严格大于下限，等于下限不走快甩分支。
        if (velocity > DictSheetDismissPolicy.VELOCITY_LOWER_PX_PER_SEC) {
            return DictSheetDismissState.Decided(
                gesture = gesture,
                verdict = DictSheetDismissVerdict.CLOSE,
                targetPositionPx = 0.0,
            )
        }
        // 慢推过线：位移比例达到阈值即关闭；等于阈值按达标处理。
        if (displacementRatio >= DictSheetDismissPolicy.DISMISS_RATIO) {
            return DictSheetDismissState.Decided(
                gesture = gesture,
                verdict = DictSheetDismissVerdict.CLOSE,
                targetPositionPx = 0.0,
            )
        }
        // 慢推不足：按上次定格回弹到对应锚点。
        return when (gesture.pinnedAnchor) {
            DictSheetDismissAnchor.TOP -> DictSheetDismissState.Decided(
                gesture = gesture,
                verdict = DictSheetDismissVerdict.SNAP_TOP,
                targetPositionPx = panelHeight,
            )
            DictSheetDismissAnchor.MIDDLE -> DictSheetDismissState.Decided(
                gesture = gesture,
                verdict = DictSheetDismissVerdict.SNAP_MIDDLE,
                targetPositionPx = gesture.middleHeightPx,
            )
        }
    }

    /**
     * 事件入口：只消费 [DictSheetDismissEvent.ReleaseGesture]，转交 [decide]；同一事件重复判决幂等。
     *
     * @param event 松手判决事件
     * @return 判决状态
     */
    fun reduce(event: DictSheetDismissEvent): DictSheetDismissState = when (event) {
        is DictSheetDismissEvent.ReleaseGesture -> decide(event.gesture)
    }

    /** 构造拒绝态：原因码与说明随快照回带，位移与速度两个度量从快照原样留痕。 */
    private fun reject(
        gesture: DictSheetDismissGesture,
        reasonCode: DictSheetDismissReasonCode,
        reason: String,
    ): DictSheetDismissState.Rejected = DictSheetDismissState.Rejected(
        gesture = gesture,
        reasonCode = reasonCode,
        reason = reason,
    )
}
