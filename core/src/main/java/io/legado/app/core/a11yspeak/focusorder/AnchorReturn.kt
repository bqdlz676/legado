package io.legado.app.core.a11yspeak.focusorder

/**
 * 跳转锚点回跳纯计算件：从链接 / 注释跳走前记住原位，返回时落回原锚点。
 *
 * 为什么用不可变历史：回跳是一次性动作——恢复后锚点清空，再次返回不得落回旧锚点；
 * 状态以新历史对象传出，本层不持有可变字段、不读系统钟。
 */
object AnchorReturn {

    /** 无锚点原因：尚未记忆任何位置。 */
    const val REASON_NO_SAVED: String = "无已记忆锚点，无可回跳位置"

    /** 已记忆的锚点（不可变）。 */
    data class AnchorPoint(
        /** 锚点焦点 id。 */
        val anchorId: String,
        /** 锚点在焦点链内的序号。 */
        val seq: Int,
    )

    /** 回跳封闭结论：已恢复 / 无锚点两态互斥，禁 `null`。 */
    sealed class AnchorVerdict {

        /** 已恢复：落回记忆锚点。 */
        data class Restored(val anchor: AnchorPoint) : AnchorVerdict()

        /** 无锚点：上层不得回跳，保持当前位置。 */
        data class NoSaved(val reason: String) : AnchorVerdict()
    }

    /** 锚点历史快照（不可变）；`saved` 为空表示当前无可回跳锚点。 */
    data class AnchorHistory(val saved: AnchorPoint? = null) {

        /** 跳走前记忆当前位置，产出一份新历史。 */
        fun remember(current: AnchorPoint): AnchorHistory = AnchorHistory(saved = current)
    }

    /**
     * 回跳入口。
     *
     * 规则：有记忆锚点 → 返回 [AnchorVerdict.Restored] 并清空历史（一次性回跳）；
     * 无记忆锚点 → 返回 [AnchorVerdict.NoSaved]，历史原样不变。
     *
     * @return 结论与回跳后的新历史；调用方须用新历史替换旧历史。
     */
    fun back(history: AnchorHistory): Pair<AnchorVerdict, AnchorHistory> {
        val saved = history.saved ?: return AnchorVerdict.NoSaved(REASON_NO_SAVED) to history
        // 一次性回跳：恢复即清锚点，防止二次返回落到已失效位置。
        return AnchorVerdict.Restored(saved) to AnchorHistory(saved = null)
    }
}
