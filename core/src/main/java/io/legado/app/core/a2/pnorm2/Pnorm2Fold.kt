package io.legado.app.core.a2.pnorm2

/**
 * 段折叠辅助件：`.` / `..` 折叠、空段压缩、越根夹取留痕。
 *
 * 为什么折叠单独成件：段栈推进规则是归一内核里最容易随口径改动的部分；
 * 独立出来后，前导 / 尾部分隔符的重组规则改动不会牵动出栈判定。
 */
internal object Pnorm2Fold {

    /**
     * 逐段推进段栈。
     *
     * 口径：
     * 1. 空段（重复分隔符 / 首尾斜杠压出）只计数，不入栈；
     * 2. `.` 段丢弃；`..` 段弹出上一段，栈空则越根夹取，标记 [FoldOutcome.escapedRoot]；
     * 3. 其余字面段入栈；同一名段不做大小写归一（归上层口径）。
     */
    fun fold(segments: List<String>): FoldOutcome {
        val stack = ArrayList<String>()
        var escapedRoot = false
        var dotCount = 0
        var parentCount = 0
        var blankCount = 0

        for (seg in segments) {
            when {
                seg.isEmpty() -> blankCount++
                seg == "." -> dotCount++
                seg == ".." -> {
                    parentCount++
                    if (stack.isNotEmpty()) {
                        stack.removeAt(stack.lastIndex)
                    } else {
                        escapedRoot = true
                    }
                }
                else -> stack.add(seg)
            }
        }
        return FoldOutcome(stack, escapedRoot, dotCount, parentCount, blankCount)
    }
}
