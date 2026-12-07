package io.legado.app.core.host.numbatch

/**
 * 编号分批宿主（纯 JVM，无 IO、无系统时钟、无协程、无随机）。
 *
 * 换算口径：
 * - 总数必须不小于 1；小于 1 按空态处理，进 Empty 态，不臆造批次。
 * - 每批容量必须不小于 1；起始号必须不小于 0；违反任一条进 Failed 态。
 * - 批数向上取整：(总数 + 容量 - 1) / 容量；末批个数 = 总数 - (批数 - 1) × 容量。
 * - 末批个数小于容量即记需补齐，缺口 = 容量 - 末批个数；整除时缺口为 0。
 */
class NumbatchHost {

    private val recorder = NumbatchStatsRecorder()

    private var initialized = false
    private var last: BatchState = BatchState(0, 0, 0, 0, 0, false, 0, 0, "")
    private var lastMark: BatchMark = BatchMark.OK

    /** 投递一个分批事件，返回分批只读快照。 */
    fun accept(event: BatchEvent): BatchState = when (event) {
        is BatchEvent.Split -> split(event.startNumber, event.totalCount, event.batchSize, event.nowMs)
        is BatchEvent.Reset -> onReset()
    }

    /** 按起始号、总数、每批容量计算批数、末批个数与补齐缺口。 */
    fun split(startNumber: Int, totalCount: Int, batchSize: Int, nowMs: Long): BatchState {
        recorder.recordSplit(nowMs)
        if (totalCount < MIN_TOTAL) {
            recorder.recordEmpty()
            initialized = true
            lastMark = BatchMark.EMPTY
            last = BatchState(
                startNumber = startNumber,
                totalCount = totalCount,
                batchSize = batchSize,
                batches = 0,
                lastBatchCount = 0,
                needFill = false,
                fillCount = 0,
                endNumber = 0,
                reason = "total count empty",
            )
            return last
        }
        if (batchSize < MIN_BATCH || startNumber < MIN_START) {
            recorder.recordInvalid()
            initialized = true
            lastMark = BatchMark.INVALID
            last = BatchState(
                startNumber = startNumber,
                totalCount = totalCount,
                batchSize = batchSize,
                batches = 0,
                lastBatchCount = 0,
                needFill = false,
                fillCount = 0,
                endNumber = 0,
                reason = "batch size or start number invalid",
            )
            return last
        }
        val batches = (totalCount + batchSize - 1) / batchSize
        val lastBatchCount = totalCount - (batches - 1) * batchSize
        val needFill = lastBatchCount < batchSize
        val fillCount = if (needFill) batchSize - lastBatchCount else 0
        val endNumber = startNumber + totalCount - 1
        initialized = true
        lastMark = if (needFill) BatchMark.SHORT else BatchMark.OK
        if (needFill) {
            recorder.recordShort()
        }
        last = BatchState(
            startNumber = startNumber,
            totalCount = totalCount,
            batchSize = batchSize,
            batches = batches,
            lastBatchCount = lastBatchCount,
            needFill = needFill,
            fillCount = fillCount,
            endNumber = endNumber,
            reason = "",
        )
        return last
    }

    /** 当前分批只读快照。 */
    fun state(): BatchState = last

    /** 当前宿主显式状态。 */
    fun stage(): BatchStage = when {
        !initialized -> BatchStage.Empty
        lastMark == BatchMark.EMPTY -> BatchStage.Empty
        lastMark == BatchMark.INVALID -> BatchStage.Failed
        lastMark == BatchMark.SHORT -> BatchStage.Degraded
        else -> BatchStage.Ready
    }

    /** 当前累计统计只读快照。 */
    fun stats(): NumbatchStats = recorder.snapshot()

    private fun onReset(): BatchState {
        initialized = false
        lastMark = BatchMark.OK
        last = BatchState(0, 0, 0, 0, 0, false, 0, 0, "")
        return last
    }

    private companion object {
        const val MIN_TOTAL: Int = 1
        const val MIN_BATCH: Int = 1
        const val MIN_START: Int = 0
    }
}
