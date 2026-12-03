package io.legado.app.ui.dict

/**
 * 释义内互链跳转返回栈纯函数状态机（[LinkJumpState] 四态 × [LinkJumpEvent] 两类）。
 *
 * 为什么存在：把「跳转入栈 → 同词条重复拒绝 → 超深拒绝 → 返回出栈 → 根处不环绕」的迁移规则从
 * ViewModel 抽成无状态纯函数：同一 `(state, event)` 两次调用结论逐字段一致；不联网、不读时钟、
 * 不持有可变状态、不就地改动入参，可在单测里逐分支推演。空键、负锚点、超长、重复、超深、栈空
 * 返回显式拒绝并留快照；到边界不越界、不抛异常、不静默兜底。
 *
 * 〔迁移口径〕
 * - 跳转前先归一：裁首尾空白、内部连续空白压成单个空格；归一后为空落拒绝（EMPTY_KEY），不发
 *   跳转、不入栈；归一后长度超 [LinkJumpLimits.MAX_KEY_LENGTH] 落拒绝（KEY_TOO_LONG）；
 * - 锚点偏移为负落拒绝（NEGATIVE_ANCHOR），非负才准入栈；
 * - 词条键已在层栈内（根层到当前层任一）→ 拒绝（DUPLICATE_TERM），幂等无操作，不产生重复层；
 * - 层数已达 [LinkJumpLimits.MAX_DEPTH] → 拒绝（DEPTH_EXCEEDED），不淘汰旧层、不静默截断；
 * - 其余情况把新记录压到栈末，落 [LinkJumpState.Jumped]，当前层为栈末；
 * - 返回：层栈为空 → 拒绝（EMPTY_STACK_BACK）；栈内仅根层 → 出栈后进 [LinkJumpState.AtRoot]
 *   （方向 BACK），不环绕；其余出栈一层落 [LinkJumpState.Returned]，回退到新栈末；
 * - 确定序：层栈次序只由跳转首现次序决定，不依赖集合 hash 序；同输入幂等，重复喂同一事件不
 *   产生附加层。
 *
 * 〔归一分工〕本件只做跳转记录所需的表层空白折叠；全角 / 繁简 / 异体 / 大小写归一归查词输入层
 * [DictQueryNormalizer]，本件不引用其字符表，避免两套字表并存（W22）。
 */
object LinkJumpMachine {

    /**
     * 迁移入口：纯函数，返回迁移后的新状态；不修改入参状态对象。
     *
     * @param state 当前跳转栈态
     * @param event 待处理事件
     * @return 迁移后的状态；边界 / 拒绝时按对应分支落态，旧快照随拒绝态保留
     */
    fun reduce(state: LinkJumpState, event: LinkJumpEvent): LinkJumpState = when (event) {
        is LinkJumpEvent.Jump -> onJump(state, event.termKey, event.anchorOffset)
        is LinkJumpEvent.Return -> onReturn(state)
    }

    /**
     * 跳转：空键 / 负锚点 / 超长 / 重复 / 超深显式拒绝；其余压栈落 [LinkJumpState.Jumped]。
     */
    private fun onJump(
        state: LinkJumpState,
        rawKey: String,
        anchorOffset: Int,
    ): LinkJumpState {
        val key = normalize(rawKey)
        if (key.isEmpty()) {
            return reject(state, rawKey, anchorOffset, LinkJumpRejectReason.EMPTY_KEY, "词条键为空，不跳转")
        }
        if (anchorOffset < 0) {
            return reject(
                state,
                rawKey,
                anchorOffset,
                LinkJumpRejectReason.NEGATIVE_ANCHOR,
                "锚点偏移为负：$anchorOffset，落点非法",
            )
        }
        if (key.length > LinkJumpLimits.MAX_KEY_LENGTH) {
            return reject(
                state,
                rawKey,
                anchorOffset,
                LinkJumpRejectReason.KEY_TOO_LONG,
                "词条键 ${key.length} 字符，超上限 ${LinkJumpLimits.MAX_KEY_LENGTH}",
            )
        }
        if (state.entries.any { it.termKey == key }) {
            return reject(
                state,
                rawKey,
                anchorOffset,
                LinkJumpRejectReason.DUPLICATE_TERM,
                "词条「$key」已在跳转栈内，不重复入栈",
            )
        }
        if (state.entries.size >= LinkJumpLimits.MAX_DEPTH) {
            return reject(
                state,
                rawKey,
                anchorOffset,
                LinkJumpRejectReason.DEPTH_EXCEEDED,
                "层数已达上限 ${LinkJumpLimits.MAX_DEPTH}，不再压新层",
            )
        }
        val pushed = state.entries + LinkJumpEntry(key, anchorOffset)
        return LinkJumpState.Jumped(pushed, pushed.last())
    }

    /**
     * 返回：栈空拒绝；仅根层出栈后进根态（BACK，不环绕）；其余出栈一层落 [LinkJumpState.Returned]。
     */
    private fun onReturn(state: LinkJumpState): LinkJumpState {
        val entries = state.entries
        if (entries.isEmpty()) {
            return reject(
                state,
                rawKey = "",
                rejectedAnchor = -1,
                reason = LinkJumpRejectReason.EMPTY_STACK_BACK,
                message = "返回栈为空，无可返回词条",
            )
        }
        val retained = entries.dropLast(1)
        if (retained.isEmpty()) {
            return LinkJumpState.AtRoot(LinkJumpDirection.BACK)
        }
        return LinkJumpState.Returned(
            entries = retained,
            restored = retained.last(),
            poppedCount = 1,
        )
    }

    /** 拒绝态构造：拒绝前快照回读（若当前已是拒绝态，继续回读其前一快照，不叠拒态）。 */
    private fun reject(
        state: LinkJumpState,
        rawKey: String,
        rejectedAnchor: Int,
        reason: LinkJumpRejectReason,
        message: String,
    ): LinkJumpState.Rejected {
        val snapshot = if (state is LinkJumpState.Rejected) state.previous else state
        return LinkJumpState.Rejected(
            reason = reason,
            rejectedKey = rawKey,
            rejectedAnchor = rejectedAnchor,
            reasonMessage = message,
            previous = snapshot,
        )
    }

    /**
     * 表层空白归一：裁首尾空白，内部连续空白压成单个空格；不做全角 / 繁简 / 大小写折叠。
     * 归一结果为空串表示输入全空白。
     */
    private fun normalize(raw: String): String = raw.trim().replace(Regex("\\s+"), " ")
}
