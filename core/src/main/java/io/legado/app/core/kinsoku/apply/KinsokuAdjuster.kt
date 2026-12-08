package io.legado.app.core.kinsoku.apply

import io.legado.app.core.kinsoku.rule.KinsokuRule

/**
 * 断点调整：把一个触发禁则的候选断点挪到最近的合法断点上；只移动断点位置，不丢字、不改文本。
 */
object KinsokuAdjuster {

    /**
     * 调整顺序：先向后（下一行方向）寻找合法断点；向后超出文本边界或超出 maxShift 后，
     * 再向前寻找；两个方向都找不到时返回原 index，保持原状交由上层兜底。
     * @param maxShift 单方向允许挪动的最大码点位置数，防止为避让禁则把行拉得过长。
     */
    fun adjust(rule: KinsokuRule, text: String, index: Int, maxShift: Int): Int {
        if (BreakProbe.isAllowed(rule, text, index)) return index // 原本合法，保持原位
        val n = text.length

        // 向后找：优先把断口推到后面最近的合法位置，尽量不压缩上一行。
        for (step in 1..maxShift) {
            val candidate = index + step
            if (candidate >= n) break // 已到文本末尾，向后无可用断点
            if (BreakProbe.isAllowed(rule, text, candidate)) return candidate
        }

        // 向后不可行再向前找：把禁则字留在上一行末尾附近，避免行首违规。
        for (step in 1..maxShift) {
            val candidate = index - step
            if (candidate <= 0) break // 已到文本开头，向前无可用断点
            if (BreakProbe.isAllowed(rule, text, candidate)) return candidate
        }

        return index // 仍找不到合法断点：回原值，不删字不改文本
    }
}
