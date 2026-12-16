package io.legado.app.core.text.layout.navstack

/**
 * 压栈回执：一次 [push] 后两栈的归宿与标记。
 *
 * @property back 压入后的后退栈（栈顶在末尾）。
 * @property forward 压入后的前进栈；新跳转成功入栈时被清空。
 * @property pushed 本次是否真正压入 back。
 * @property dupPush 与 back 栈顶完全相同，未重复压入。
 * @property invalid 跳转点非法，未入栈。
 * @property assumed 容量上限不可信，回落默认值。
 * @property trimmed 本次被容量丢弃的最旧条目（按入栈先后）。
 * @property effectiveCap 本次实际生效的容量上限。
 */
data class PushResult(
    val back: List<Stop>,
    val forward: List<Stop>,
    val pushed: Boolean,
    val dupPush: Boolean,
    val invalid: Boolean,
    val assumed: Boolean,
    val trimmed: List<Stop>,
    val effectiveCap: Int,
)

/**
 * 导航栈压栈：把跳转点压入后退栈；一次新跳转使「前进」全部失效（浏览器语义）。
 *
 * 为什么新跳转必清 forward：后退再前进形成的旧目标已被新路径取代，保留会让
 * 前进跳到过期位置。栈深封顶，超出丢最旧一条，避免长阅读内存无界增长。
 */
object Push {

    /** 默认后退栈容量；cap ≤0 时回落此值。 */
    const val DEFAULT_CAP: Int = 50

    /**
     * @param back 后退栈；原地压入，栈顶为末尾。
     * @param forward 前进栈；成功入栈后清空。
     * @param stop 待压跳转点；[Stop.invalid] 跳过。
     * @param cap 后退栈容量上限；≤0 回落 [DEFAULT_CAP] 并标 [PushResult.assumed]。
     * @param stats 可选记账。
     */
    fun push(
        back: MutableList<Stop>,
        forward: MutableList<Stop>,
        stop: Stop,
        cap: Int = DEFAULT_CAP,
        stats: NavStackStats? = null,
    ): PushResult {
        stats?.recordPush()

        val effectiveCap = if (cap <= 0) DEFAULT_CAP else cap
        val capAssumed = cap <= 0
        if (capAssumed) stats?.recordAssumed()

        if (stop.invalid) {
            stats?.recordInvalid()
            stats?.sampleDepth(back, forward)
            return PushResult(
                back = back.toList(),
                forward = forward.toList(),
                pushed = false,
                dupPush = false,
                invalid = true,
                assumed = capAssumed,
                trimmed = emptyList(),
                effectiveCap = effectiveCap,
            )
        }

        if (back.lastOrNull() == stop) {
            stats?.recordDupPush()
            stats?.sampleDepth(back, forward)
            return PushResult(
                back = back.toList(),
                forward = forward.toList(),
                pushed = false,
                dupPush = true,
                invalid = false,
                assumed = capAssumed,
                trimmed = emptyList(),
                effectiveCap = effectiveCap,
            )
        }

        back.add(stop)
        if (stop.clamped) stats?.recordClamped()
        if (stop.assumed) stats?.recordAssumed()

        // 新跳转使旧前进路径全部失效。
        forward.clear()

        val trimmed = mutableListOf<Stop>()
        while (back.size > effectiveCap) {
            trimmed += back.removeAt(0)
        }
        if (trimmed.isNotEmpty()) stats?.recordTrimmed(trimmed.size)

        stats?.sampleDepth(back, forward)
        return PushResult(
            back = back.toList(),
            forward = forward.toList(),
            pushed = true,
            dupPush = false,
            invalid = false,
            assumed = capAssumed,
            trimmed = trimmed.toList(),
            effectiveCap = effectiveCap,
        )
    }
}
