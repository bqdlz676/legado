package io.legado.app.core.text.layout.navstack

/**
 * 后退回执：一次 [back] 弹出的目标与两栈归宿。
 *
 * @property target 后退目标；空栈返 null（不许伪造位置）。
 * @property back 弹出后的后退栈。
 * @property forward 压入当前点后的前进栈。
 * @property popped 本次是否成功弹出目标。
 * @property emptyStack 后退栈为空，无目标可退。
 * @property selfLoop 目标与当前点相同：后退到原处等于没动，留痕供上层忽略提示。
 */
data class BackResult(
    val target: Stop?,
    val back: List<Stop>,
    val forward: List<Stop>,
    val popped: Boolean,
    val emptyStack: Boolean,
    val selfLoop: Boolean,
)

/**
 * 后退：弹出后退栈顶作为目标，把当前点压入前进栈。
 *
 * 为什么空栈必须返 null：伪造一个章页会让后退跳错章；空即是无可用历史，归上层
 * 给出「无路可退」的明示，而不是兜底到章首。
 */
object Back {

    /**
     * @param back 后退栈；原地弹出栈顶。
     * @param forward 前进栈；当前点压入末尾。
     * @param current 调用后退时读者所在点。
     * @param stats 可选记账。
     */
    fun back(
        back: MutableList<Stop>,
        forward: MutableList<Stop>,
        current: Stop,
        stats: NavStackStats? = null,
    ): BackResult {
        stats?.recordBack()

        if (back.isEmpty()) {
            stats?.recordEmptyStack()
            stats?.sampleDepth(back, forward)
            return BackResult(
                target = null,
                back = back.toList(),
                forward = forward.toList(),
                popped = false,
                emptyStack = true,
                selfLoop = false,
            )
        }

        val target = back.removeAt(back.size - 1)
        forward.add(current)
        val selfLoop = target == current

        stats?.recordPopped()
        if (selfLoop) stats?.recordSelfLoop()
        stats?.sampleDepth(back, forward)

        return BackResult(
            target = target,
            back = back.toList(),
            forward = forward.toList(),
            popped = true,
            emptyStack = false,
            selfLoop = selfLoop,
        )
    }
}
