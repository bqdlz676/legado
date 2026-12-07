package io.legado.app.core.host.marginblank

/**
 * 页边批注空态宿主：无批注 / 页高为 0 / 锚点越界三种空态 → 文案键与建议。
 * 为什么判定集中在这里：三类空态的兜底文案必须一致，散到视图层会出现漏兜底白屏；
 * 适用条件：纯内存判定，不做 IO，不等异步，不取系统时钟。
 */
class MarginblankHost {

    /**
     * 主入口：入参闸 → 撞车降级 → 三类空态依次匹配 → 正常态返回 Empty。
     * 二阶影响：空态种类被埋点与插画层消费，故 kind 只取固定常量，不许传自由字符串。
     */
    fun assemble(input: MarginblankInput): MarginblankResult {
        if (input.noteCount < 0) {
            return MarginblankResult.Failed(
                code = MarginblankKey.CODE_COUNT_NEGATIVE,
                reasonKey = MarginblankKey.KEY_COUNT_NEGATIVE,
                nowMs = input.nowMs
            )
        }
        if (input.pageHeight < 0) {
            return MarginblankResult.Failed(
                code = MarginblankKey.CODE_PAGE_NEGATIVE,
                reasonKey = MarginblankKey.KEY_PAGE_NEGATIVE,
                nowMs = input.nowMs
            )
        }
        if (input.noteCount == 0 && input.pageHeight == 0) {
            return MarginblankResult.Degraded(
                copyKey = MarginblankKey.KEY_BOTH_EMPTY,
                reasonKey = MarginblankKey.KEY_COLLISION,
                nowMs = input.nowMs
            )
        }
        if (input.noteCount == 0) {
            return MarginblankResult.Ready(
                copyKey = MarginblankKey.KEY_NO_NOTE_TITLE,
                suggestionKey = MarginblankKey.KEY_NO_NOTE_SUGGEST,
                kind = MarginblankKind.NO_NOTE,
                nowMs = input.nowMs
            )
        }
        if (input.pageHeight == 0) {
            return MarginblankResult.Ready(
                copyKey = MarginblankKey.KEY_PAGE_ZERO_TITLE,
                suggestionKey = MarginblankKey.KEY_PAGE_ZERO_SUGGEST,
                kind = MarginblankKind.PAGE_ZERO,
                nowMs = input.nowMs
            )
        }
        if (input.anchorSeen && (input.anchorY < 0 || input.anchorY >= input.pageHeight)) {
            return MarginblankResult.Ready(
                copyKey = MarginblankKey.KEY_ANCHOR_OOB_TITLE,
                suggestionKey = MarginblankKey.KEY_ANCHOR_OOB_SUGGEST,
                kind = MarginblankKind.ANCHOR_OOB,
                nowMs = input.nowMs
            )
        }
        return MarginblankResult.Empty(
            reasonKey = MarginblankKey.KEY_NOT_BLANK,
            nowMs = input.nowMs
        )
    }

    /** 空态种类：Ready 报自己的 kind，其余状态一律 NONE，供插画层与埋点归并。 */
    fun kindOf(result: MarginblankResult): String = when (result) {
        is MarginblankResult.Ready -> result.kind
        is MarginblankResult.Degraded -> MarginblankKind.NONE
        is MarginblankResult.Empty -> MarginblankKind.NONE
        is MarginblankResult.Failed -> MarginblankKind.NONE
    }

    /** 下一步建议键：Ready 给建议，Degraded 与其余状态给空动作键。 */
    fun suggestionOf(result: MarginblankResult): String = when (result) {
        is MarginblankResult.Ready -> result.suggestionKey
        is MarginblankResult.Degraded -> MarginblankKey.KEY_ACTION_NONE
        is MarginblankResult.Empty -> MarginblankKey.KEY_ACTION_NONE
        is MarginblankResult.Failed -> MarginblankKey.KEY_ACTION_NONE
    }
}
