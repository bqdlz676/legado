package io.legado.app.core.host.sigorder

/**
 * 帖序校核状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：帖号、折标位 ≥0 合法，任一负值落 Failed；空序列落 Empty；
 * 相邻前帖号 ≥ 后帖号即判错帖；首个错位取第一对逆序相邻对下标；
 * 交换次数按升序冒泡统计相邻交换（逆序数），全程整数运算。
 */
class SigorderHost {

    /** 当前校核结果（不可变，外部只读）。 */
    var state: OrderResult = OrderResult(
        entries = emptyList(),
        ordered = true,
        firstDisorder = -1,
        swapCount = 0,
        disorderPairs = 0,
    )
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: SigOrderStage = SigOrderStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: SigOrderMark = SigOrderMark.READY
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: SigorderStats = SigorderStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: SigOrderEvent): OrderResult {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is SigOrderEvent.Arrange -> onArrange(event)
            SigOrderEvent.Reset -> onReset()
        }
    }

    private fun onArrange(e: SigOrderEvent.Arrange): OrderResult {
        if (e.entries.isEmpty()) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = SigOrderMark.EMPTY
            lastHint = "sig-order-empty"
            reasonCode = 0
            state = OrderResult(
                entries = emptyList(),
                ordered = true,
                firstDisorder = -1,
                swapCount = 0,
                disorderPairs = 0,
            )
            configured = true
            stage = SigOrderStage.Empty
            return state
        }
        for (entry in e.entries) {
            if (entry.sigNo < 0 || entry.mark < 0) {
                stats = stats.copy(invalidCount = stats.invalidCount + 1)
                lastMark = SigOrderMark.INVALID
                lastHint = "sig-order-invalid"
                reasonCode = CODE_INVALID_INPUT
                stage = SigOrderStage.Failed
                return state
            }
        }
        var firstDisorder = -1
        var disorderPairs = 0
        for (i in 0 until e.entries.size - 1) {
            if (e.entries[i].sigNo >= e.entries[i + 1].sigNo) {
                disorderPairs += 1
                if (firstDisorder < 0) firstDisorder = i
            }
        }
        val swapCount = countSwaps(e.entries.map { it.sigNo })
        val ordered = disorderPairs == 0
        state = OrderResult(
            entries = e.entries,
            ordered = ordered,
            firstDisorder = firstDisorder,
            swapCount = swapCount,
            disorderPairs = disorderPairs,
        )
        configured = true
        reasonCode = 0
        stats = stats.copy(
            disorderCount = stats.disorderCount + if (ordered) 0 else 1,
            entryTotal = stats.entryTotal + e.entries.size,
            swapTotal = stats.swapTotal + swapCount,
        )
        lastMark = if (ordered) SigOrderMark.READY else SigOrderMark.DISORDER
        lastHint = if (ordered) "" else "sig-order-disorder"
        refreshStage(!ordered)
        return state
    }

    /** 冒泡统计逆序数：复制原序列，相邻逆序即交换并计数。 */
    private fun countSwaps(sigNos: List<Int>): Int {
        val arr = IntArray(sigNos.size) { sigNos[it] }
        var swaps = 0
        for (i in arr.indices) {
            for (j in 0 until arr.size - 1 - i) {
                if (arr[j] > arr[j + 1]) {
                    val tmp = arr[j]
                    arr[j] = arr[j + 1]
                    arr[j + 1] = tmp
                    swaps += 1
                }
            }
        }
        return swaps
    }

    private fun onReset(): OrderResult {
        state = OrderResult(
            entries = emptyList(),
            ordered = true,
            firstDisorder = -1,
            swapCount = 0,
            disorderPairs = 0,
        )
        configured = false
        stage = SigOrderStage.Empty
        reasonCode = 0
        lastMark = SigOrderMark.READY
        lastHint = ""
        return state
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage(disorder: Boolean) {
        if (stage == SigOrderStage.Failed) return
        stage = when {
            !configured -> SigOrderStage.Empty
            disorder -> SigOrderStage.Degraded
            else -> SigOrderStage.Ready
        }
    }

    companion object {
        const val CODE_INVALID_INPUT = 1
    }
}
