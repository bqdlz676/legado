package io.legado.app.core.text.layout.gesture

/**
 * 手势统计：各动作计数、各手势计数、歧义次数、总判次。
 *
 * 纯累加只读快照；不回写判定器与策略，不做持久化。同一会话内由单一调用方顺序记录，
 * 不做并发加锁；跨线程汇总结论由上层另拍快照。
 */
class GestureStats {

    private val actionCounts: MutableMap<Action, Int> = mutableMapOf()
    private val gestureCounts: MutableMap<Gesture, Int> = mutableMapOf()

    /** 被判为歧义的次数（双阈值同时满足，见 [Classification.ambiguous]）。 */
    var ambiguousCount: Int = 0
        private set

    /** 累计判次；每条 [record] 加一，含未命中 [Gesture.NONE]。 */
    var total: Int = 0
        private set

    /** 记一条判定结果：动作计数、手势计数、歧义标记分别累加。 */
    fun record(action: Action, classification: Classification) {
        total += 1
        actionCounts[action] = (actionCounts[action] ?: 0) + 1
        gestureCounts[classification.gesture] = (gestureCounts[classification.gesture] ?: 0) + 1
        if (classification.ambiguous) ambiguousCount += 1
    }

    /** 某动作累计次数；未出现记 0。 */
    fun countOf(action: Action): Int = actionCounts[action] ?: 0

    /** 某手势累计次数；未出现记 0。 */
    fun countOf(gesture: Gesture): Int = gestureCounts[gesture] ?: 0
}
