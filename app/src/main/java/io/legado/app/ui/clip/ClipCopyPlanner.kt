package io.legado.app.ui.clip

/**
 * 剪贴板复制动作受理纯函数裁决器（无状态、无平台依赖；同输入两次调用结论逐字段一致）。
 *
 * 为什么存在：把 [ClipCopyState] 四出口的受理 / 截断 / 合并 / 拒绝规则从展示层抽成可单测的纯
 * 规则：不联网、不读系统剪贴板、不读时钟、不就地改入参；裁决结果幂等，文本按输入原序，不依赖
 * hash 序。边界输入显式落 sealed 分支，不抛异常、不出 `null`、不静默降级。
 *
 * 〔裁决次序，固定便于回源〕
 * 1. 上限闸：`limit == 0` → [ClipCopyRejectReason.LIMIT_ZERO]；`limit < 0` →
 *    [ClipCopyRejectReason.LIMIT_NEGATIVE]。上限不合法时不进入内容闸。
 * 2. 内容闸：空串 → [ClipCopyRejectReason.EMPTY_CONTENT]；纯空白 →
 *    [ClipCopyRejectReason.BLANK_CONTENT]。
 * 3. 重复闸：新内容与快照 `lastText` 逐字符相同 → [ClipCopyState.Merged]，计次不递增。
 * 4. 长度闸：长度 ≤ 上限 → [ClipCopyState.Accepted]；长度 > 上限 → [ClipCopyState.Clamped]
 *    取前段并留痕原始长度 / 保留长度 / 截断标志。
 *
 * 〔分工边界〕本件只做动作受理与截断判定；平台剪贴板读写归后置接线层与
 * `core/port/ClipboardPort`；词条字段拼装归 `ui/dict/DictCopyComposer`；链接归一归
 * `ui/web/WebUrlNormalizer`。本件不拼装富文本、不做 URL 规范化、不持有历史栈（快照只回带上一轮）。
 */
object ClipCopyPlanner {

    /**
     * 受理主入口：纯函数，把「当前快照 + 新复制内容 + 长度上限」裁决成 [ClipCopyState] 四态之一；
     * 不修改入参快照与字符串。
     *
     * @param snapshot 当前复制快照（不被修改）；初始取 [ClipCopySnapshot.initial]。
     * @param content 新复制内容原始串；空串 / 纯空白落拒绝态。
     * @param limit 长度上限（UTF-16 码元计，[Int]）；必须显式为正，0 / 负落拒绝态。
     * @return [ClipCopyState.Accepted] / [ClipCopyState.Clamped] / [ClipCopyState.Merged] /
     *   [ClipCopyState.Rejected]；不出 `null`。
     */
    fun plan(
        snapshot: ClipCopySnapshot,
        content: String,
        limit: Int = ClipCopyLimits.DEFAULT_MAX_LENGTH,
    ): ClipCopyState {
        if (limit == 0) {
            return reject(
                reason = ClipCopyRejectReason.LIMIT_ZERO,
                detail = "长度上限为 0：没有任何字符可受理，整段拒绝",
                content = content,
            )
        }
        if (limit < 0) {
            return reject(
                reason = ClipCopyRejectReason.LIMIT_NEGATIVE,
                detail = "长度上限为负（$limit）：上限不是合法正整数，整段拒绝，不静默按兜底上限处理",
                content = content,
            )
        }
        if (content.isEmpty()) {
            return reject(
                reason = ClipCopyRejectReason.EMPTY_CONTENT,
                detail = "复制内容为空串，不发起受理",
                content = content,
            )
        }
        if (content.isBlank()) {
            return reject(
                reason = ClipCopyRejectReason.BLANK_CONTENT,
                detail = "复制内容为纯空白，去空白后长度为 0，不发起受理",
                content = content,
            )
        }
        if (content == snapshot.lastText) {
            return ClipCopyState.Merged(
                lastText = snapshot.lastText,
                acceptedCount = snapshot.acceptedCount,
            )
        }

        val nextCount = snapshot.acceptedCount + 1
        if (content.length <= limit) {
            return ClipCopyState.Accepted(
                text = content,
                length = content.length,
                acceptedCount = nextCount,
            )
        }

        val kept = content.take(limit)
        return ClipCopyState.Clamped(
            text = kept,
            originalLength = content.length,
            keptLength = kept.length,
            truncated = true,
            acceptedCount = nextCount,
        )
    }

    /** 构造拒绝态：原因码、人读说明与原文留痕，不出 `null` 兜底。 */
    private fun reject(
        reason: ClipCopyRejectReason,
        detail: String,
        content: String,
    ): ClipCopyState.Rejected = ClipCopyState.Rejected(
        reason = reason,
        detail = detail,
        rawContent = content,
    )
}
