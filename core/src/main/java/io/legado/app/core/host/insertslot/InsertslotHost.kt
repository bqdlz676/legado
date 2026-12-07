package io.legado.app.core.host.insertslot

/**
 * 槽位容限宿主（纯 JVM，无 IO、无系统时钟、无协程、无正则、无随机）。
 *
 * 判定口径（按顺序命中即返回）：
 * - 书脊厚为负、单页厚非正、夹页数为负：进 Failed 态，不做容限推算。
 * - 夹页数为 0：进 Empty 态，没有需要规划的夹页。
 * - 容量 = 书脊厚 / 单页厚（整除，单页厚已判正）。
 * - 均摊槽厚 = 书脊厚 / 夹页数（整除，夹页数已判正）。
 * - 请求份数不超过容量：进 Ready 态；超出则进 Degraded 态，溢出份数从容量位
 *   起向后给建议抽出索引。
 */
class InsertslotHost {

    private val recorder = InsertslotStatsRecorder()

    private var initialized = false
    private var current: SlotStage = SlotStage.Empty
    private var last: SlotOut = blankState(0L)

    /** 投递一个槽位规划事件，返回容限结果。 */
    fun accept(event: SlotEvent): SlotOut = when (event) {
        is SlotEvent.Plan -> plan(
            sheetCount = event.sheetCount,
            spineThickness = event.spineThickness,
            sheetThickness = event.sheetThickness,
            nowMs = event.nowMs,
        )

        SlotEvent.Reset -> onReset()
    }

    /** 上报夹页数、书脊厚与单页厚，返回能否同时夹入及抽出建议。 */
    fun plan(sheetCount: Int, spineThickness: Int, sheetThickness: Int, nowMs: Long): SlotOut {
        recorder.recordEvent()
        if (spineThickness < 0 || sheetThickness <= 0 || sheetCount < 0) {
            recorder.recordFailed()
            current = SlotStage.Failed
            initialized = true
            last = blankState(nowMs)
            return last
        }
        if (sheetCount == 0) {
            recorder.recordEmpty()
            current = SlotStage.Empty
            initialized = true
            last = blankState(nowMs)
            return last
        }
        val capacity = spineThickness / sheetThickness
        val slotThickness = spineThickness / sheetCount
        val fits = sheetCount <= capacity
        val overflow = if (fits) 0 else sheetCount - capacity
        val removable = ArrayList<Int>()
        if (!fits) {
            for (i in capacity until sheetCount) {
                removable.add(i)
            }
            recorder.recordOverCapacity()
            recorder.recordSuggestedRemoval(removable.size)
            recorder.recordDegraded()
            current = SlotStage.Degraded
        } else {
            recorder.recordReady()
            current = SlotStage.Ready
        }
        initialized = true
        last = SlotOut(
            requested = sheetCount,
            capacity = capacity,
            slotThickness = slotThickness,
            fits = fits,
            overflow = overflow,
            removable = removable,
            nowMs = nowMs,
        )
        return last
    }

    /** 当前容限只读结果。 */
    fun state(): SlotOut = last

    /** 当前宿主显式状态。 */
    fun stage(): SlotStage = if (!initialized) SlotStage.Empty else current

    /** 当前累计统计只读快照。 */
    fun stats(): InsertslotStats = recorder.snapshot()

    private fun onReset(): SlotOut {
        initialized = false
        current = SlotStage.Empty
        last = blankState(0L)
        return last
    }

    private fun blankState(nowMs: Long): SlotOut =
        SlotOut(0, 0, 0, false, 0, emptyList(), nowMs)
}
