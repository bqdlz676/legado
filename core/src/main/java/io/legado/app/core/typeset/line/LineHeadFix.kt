package io.legado.app.core.typeset.line

import io.legado.app.core.typeset.punct.Kind
import io.legado.app.core.typeset.punct.PunctClass

/** 行首闭标点处理档：悬挂（探出边距）/ 回缩（收回前字怀内）。 */
enum class HeadMode { HANG, RETRACT }

/** 建议动作：无需处理 / 行首悬挂 / 行首回缩。 */
enum class HeadAction { NONE, HANG_HEAD, RETRACT_HEAD }

/**
 * 行首修正建议：[action] 为建议动作，[amount] 为对应宽度修正量（正值），
 * [reason] 为可读缘由，供上层留痕与调试回源。
 */
data class FixAction(
    val action: HeadAction,
    val amount: Float,
    val reason: String,
)

/**
 * 行首字符若为闭标点，按档位给出悬挂或回缩建议；非闭标点返回 [HeadAction.NONE]。
 * 修正量不超过半字宽；字宽非正时回落 0，不抛异常。
 */
object LineHeadFix {

    /** 闭标点行首修正比例：半字。 */
    const val FIX_RATIO: Float = 0.5f

    fun advise(codePoint: Int, mode: HeadMode, charWidth: Float): FixAction {
        if (PunctClass.classify(codePoint) != Kind.CLOSE) {
            return FixAction(HeadAction.NONE, 0f, "非闭标点，行首无需修正")
        }
        if (charWidth <= 0f) return FixAction(HeadAction.NONE, 0f, "字宽非正，修正量归零")

        return when (mode) {
            HeadMode.HANG -> FixAction(
                action = HeadAction.HANG_HEAD,
                amount = charWidth * FIX_RATIO,
                reason = "闭标点行首悬挂半字，探出左边距",
            )
            HeadMode.RETRACT -> FixAction(
                action = HeadAction.RETRACT_HEAD,
                amount = charWidth * FIX_RATIO,
                reason = "闭标点行首回缩半字，收回前字怀内",
            )
        }
    }
}
