package io.legado.app.core.host.slatorder

/**
 * 简序迁移器（纯 JVM，可单测；全程整数）。
 *
 * 判定口径：
 * - 有序：相邻元素均满足 a[i] <= a[i+1]；
 * - 首个错位索引：首个 a[i] > a[i+1] 的下标 i，有序或不足两简时为 -1；
 * - 需交换次数：逆序对个数（相邻交换归位所需次数），双层计数，无除法；
 * - 空序列落 Empty；负时刻、越界标记索引落 Failed；被标记疑点落 Degraded。
 */
class SlatorderHost {

    /** 当前简序面孔（不可变，外部只读）。 */
    var state: SlatorderFace = emptyFace()
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: SlatorderStage = SlatorderStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: SlatorderMark = SlatorderMark.PLAIN
        private set

    /** 最近一次可读提示码（无则空串）。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: SlatorderStats = SlatorderStats.Empty
        private set

    /** 事件入口。 */
    fun dispatch(event: SlatorderEvent): SlatorderFace {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is SlatorderEvent.Load -> onLoad(event.sequence, event.nowMs)
            is SlatorderEvent.Flag -> onFlag(event.index)
            SlatorderEvent.Reset -> onReset()
        }
    }

    /** 载入一批简序，算出有序性、首个错位索引与逆序对数。 */
    fun load(sequence: List<Int>, nowMs: Long): SlatorderFace {
        if (nowMs < 0L) {
            return markInvalid("negative-time", "nowMs is negative")
        }
        if (sequence.isEmpty()) {
            state = emptyFace()
            stats = stats.copy(placeholderCount = stats.placeholderCount + 1)
            lastMark = SlatorderMark.EMPTY
            lastHint = "sequence-empty"
            stage = SlatorderStage.Empty
            reason = ""
            return state
        }

        val firstMisplaced = firstMisplaced(sequence)
        val swapsNeeded = inversionCount(sequence)
        state = SlatorderFace(
            size = sequence.size,
            sequence = sequence.toList(),
            isSorted = firstMisplaced < 0,
            firstMisplaced = firstMisplaced,
            swapsNeeded = swapsNeeded,
            flagged = false,
        )
        stats = stats.copy(finishedCount = stats.finishedCount + 1)
        lastMark = SlatorderMark.READY
        lastHint = ""
        stage = SlatorderStage.Ready
        reason = ""
        return state
    }

    /** 把指定索引标为乱序疑点；越界落 Failed，不抛异常。 */
    fun flag(index: Int): SlatorderFace {
        if (state.size == 0) {
            return markInvalid("no-sequence", "flag before load")
        }
        if (index < 0 || index >= state.size) {
            return markInvalid("index-out-of-range", "flag index $index beyond 0..${state.size - 1}")
        }
        state = state.copy(flagged = true)
        stats = stats.copy(flaggedCount = stats.flaggedCount + 1)
        lastMark = SlatorderMark.FLAGGED
        lastHint = "flagged:$index"
        stage = SlatorderStage.Degraded
        reason = ""
        return state
    }

    private fun firstMisplaced(sequence: List<Int>): Int {
        for (i in 0 until sequence.size - 1) {
            if (sequence[i] > sequence[i + 1]) {
                return i
            }
        }
        return -1
    }

    private fun inversionCount(sequence: List<Int>): Int {
        var inversions = 0
        for (i in sequence.indices) {
            for (j in i + 1 until sequence.size) {
                if (sequence[i] > sequence[j]) {
                    inversions += 1
                }
            }
        }
        return inversions
    }

    private fun onLoad(sequence: List<Int>, nowMs: Long): SlatorderFace = load(sequence, nowMs)

    private fun onFlag(index: Int): SlatorderFace = flag(index)

    private fun markInvalid(hint: String, cause: String): SlatorderFace {
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
        lastMark = SlatorderMark.INVALID
        lastHint = hint
        stage = SlatorderStage.Failed
        reason = cause
        return state
    }

    private fun onReset(): SlatorderFace {
        state = emptyFace()
        stage = SlatorderStage.Empty
        reason = ""
        lastMark = SlatorderMark.PLAIN
        lastHint = ""
        return state
    }

    private fun emptyFace(): SlatorderFace = SlatorderFace(
        size = 0,
        sequence = emptyList(),
        isSorted = true,
        firstMisplaced = -1,
        swapsNeeded = 0,
        flagged = false,
    )
}
