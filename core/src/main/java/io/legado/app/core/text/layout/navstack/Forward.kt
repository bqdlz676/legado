package io.legado.app.core.text.layout.navstack

/**
 * 前进回执：一次 [forward] 弹出的目标与两栈归宿。
 *
 * @property target 前进目标；空栈返 null（不许伪造位置）。
 * @property back 压入当前点后的后退栈。
 * @property forward 弹出后的前进栈。
 * @property popped 本次是否成功弹出目标。
 * @property emptyStack 前进栈首次为空，无目标可进。
 * @property exhausted 连续落空：前进已耗尽到空栈后再前进一次。
 */
data class ForwardResult(
    val target: Stop?,
    val back: List<Stop>,
    val forward: List<Stop>,
    val popped: Boolean,
    val emptyStack: Boolean,
    val exhausted: Boolean,
)

/**
 * 前进：弹出前进栈顶作为目标，把当前点压入后退栈。
 *
 * 与 [Back] 对称：前进只消费后退期间留下的回退路径；栈空即无路径，返 null，
 * 不得兜底到章首或伪造上一条位置。
 */
object Forward {

    /**
     * @param back 后退栈；当前点压入末尾。
     * @param forward 前进栈；原地弹出栈顶。
     * @param current 调用前进时读者所在点。
     * @param stats 可选记账。
     */
    fun forward(
        back: MutableList<Stop>,
        forward: MutableList<Stop>,
        current: Stop,
        stats: NavStackStats? = null,
    ): ForwardResult {
        stats?.recordForward()

        if (forward.isEmpty()) {
            val exhausted = stats?.noteForwardEmpty() ?: false
            // stats 静态类型仍为 NavStackStats?：exhausted 是由 Elvis 推出的局部 Boolean，
            // Kotlin 不会把“exhausted 为真”反推为 stats 非空，两个分支都保留安全调用。
            if (exhausted) stats?.recordExhausted() else stats?.recordEmptyStack()
            stats?.sampleDepth(back, forward)
            return ForwardResult(
                target = null,
                back = back.toList(),
                forward = forward.toList(),
                popped = false,
                emptyStack = !exhausted,
                exhausted = exhausted,
            )
        }

        val target = forward.removeAt(forward.size - 1)
        back.add(current)

        stats?.noteForwardOk()
        stats?.recordPopped()
        stats?.sampleDepth(back, forward)

        return ForwardResult(
            target = target,
            back = back.toList(),
            forward = forward.toList(),
            popped = true,
            emptyStack = false,
            exhausted = false,
        )
    }
}
