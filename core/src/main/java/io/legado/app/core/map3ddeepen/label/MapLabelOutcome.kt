package io.legado.app.core.map3ddeepen.label

/**
 * 标注隐藏原因封闭枚举：两类兜底口径分开留痕，便于接线层分别处置。
 *
 * 为什么锚点越界与避让失败分开：前者是投影 / 视野问题（标注本来就不该出现在这一屏），
 * 后者是版面拥挤问题（需要调间距或降优先级）；混记一条会让拥挤排查被越界噪声淹没。
 */
enum class LabelHideReason {

    /** 锚点已在视口外（左 / 上 / 右 / 下越界），本屏不显示。 */
    ANCHOR_OUTSIDE_VIEWPORT,

    /** 向下移位到底、回卷顶部后仍与同 kind 已占位槽冲突，降级为不显示。 */
    NO_ROOM_AFTER_WRAP,
}

/**
 * 单条标注布局结果封闭族：占位成功落槽，避让失败降级隐藏并记原因。
 *
 * 为什么成功 / 失败同属一族：布局遍历逐条产出结果，统一封口后上层一次归集 placed /
 * hidden 两列，不需要在引擎里回写两份状态。
 */
sealed interface MapLabelOutcome {

    /** 占位成功：标注落在 [slot]；[attempts] 为探测的行数（含锚点行与回卷行）。 */
    data class Placed(
        val candidate: MapLabelCandidate,
        val slot: LabelSlot,
        val attempts: Int,
    ) : MapLabelOutcome

    /** 避让失败：标注不显示；[reason] 记录降级原因。 */
    data class Hidden(
        val candidate: MapLabelCandidate,
        val reason: LabelHideReason,
    ) : MapLabelOutcome
}
