package io.legado.app.core.host.insertblank

/**
 * 夹页空态宿主（纯 JVM，无 IO、无系统时钟、无协程、无正则、无随机）。
 *
 * 判定口径（按顺序命中即返回）：
 * - 夹页数为负或书厚为负：进 Failed 态，给异常返回建议。
 * - 夹页数为 0：进 Empty 态，命中无夹页文案。
 * - 书厚为 0：进 Empty 态，命中零书厚文案。
 * - 索引越界（负、大于等于夹页数）：进 Empty 态，命中非法索引文案。
 * - 书厚低于最小可用厚度：进 Degraded 态，给减页或换章建议。
 * - 以上均未命中：进 Ready 态，给出排布正常文案。
 */
class InsertblankHost {

    private val recorder = InsertblankStatsRecorder()

    private var initialized = false
    private var current: BlankStage = BlankStage.Empty
    private var last: BlankOut = blankState(0L)

    /** 投递一个空态探测事件，返回文案结果。 */
    fun accept(event: BlankEvent): BlankOut = when (event) {
        is BlankEvent.Probe -> probe(
            sheetCount = event.sheetCount,
            bookThickness = event.bookThickness,
            index = event.index,
            nowMs = event.nowMs,
        )

        BlankEvent.Reset -> onReset()
    }

    /** 上报夹页数、书厚与索引，返回命中的空态文案。 */
    fun probe(sheetCount: Int, bookThickness: Int, index: Int, nowMs: Long): BlankOut {
        recorder.recordEvent()
        if (sheetCount < 0 || bookThickness < 0) {
            recorder.recordFailed()
            current = BlankStage.Failed
            initialized = true
            last = BlankOut(KEY_ILLEGAL, MSG_ILLEGAL, SUG_ILLEGAL, REASON_ILLEGAL, nowMs)
            return last
        }
        if (sheetCount == 0) {
            recorder.recordEmpty()
            recorder.recordNone()
            current = BlankStage.Empty
            initialized = true
            last = BlankOut(KEY_NONE, MSG_NONE, SUG_NONE, REASON_NONE, nowMs)
            return last
        }
        if (bookThickness == 0) {
            recorder.recordEmpty()
            recorder.recordThicknessZero()
            current = BlankStage.Empty
            initialized = true
            last = BlankOut(KEY_THICKNESS, MSG_THICKNESS, SUG_THICKNESS, REASON_THICKNESS, nowMs)
            return last
        }
        if (index < 0 || index >= sheetCount) {
            recorder.recordEmpty()
            recorder.recordIndexIllegal()
            current = BlankStage.Empty
            initialized = true
            last = BlankOut(KEY_INDEX, MSG_INDEX, SUG_INDEX, REASON_INDEX, nowMs)
            return last
        }
        if (bookThickness < MIN_THICKNESS) {
            recorder.recordDegraded()
            current = BlankStage.Degraded
            initialized = true
            last = BlankOut(KEY_THIN, MSG_THIN, SUG_THIN, REASON_THIN, nowMs)
            return last
        }
        recorder.recordReady()
        current = BlankStage.Ready
        initialized = true
        last = BlankOut(KEY_READY, MSG_READY, SUG_READY, REASON_OK, nowMs)
        return last
    }

    /** 当前文案只读结果。 */
    fun state(): BlankOut = last

    /** 当前宿主显式状态。 */
    fun stage(): BlankStage = if (!initialized) BlankStage.Empty else current

    /** 当前累计统计只读快照。 */
    fun stats(): InsertblankStats = recorder.snapshot()

    private fun onReset(): BlankOut {
        initialized = false
        current = BlankStage.Empty
        last = blankState(0L)
        return last
    }

    private fun blankState(nowMs: Long): BlankOut =
        BlankOut("", "", "", REASON_OK, nowMs)

    private companion object {
        const val MIN_THICKNESS = 2

        const val KEY_NONE = "insert.blank.none"
        const val KEY_THICKNESS = "insert.blank.thickness"
        const val KEY_INDEX = "insert.blank.index"
        const val KEY_ILLEGAL = "insert.blank.illegal"
        const val KEY_THIN = "insert.blank.thin"
        const val KEY_READY = "insert.ready"

        const val MSG_NONE = "当前书中没有夹页。"
        const val MSG_THICKNESS = "书厚为 0，无法排布夹页。"
        const val MSG_INDEX = "夹页索引无效。"
        const val MSG_ILLEGAL = "夹页信息无效，已按异常处理。"
        const val MSG_THIN = "书脊过薄，夹页可能夹不稳。"
        const val MSG_READY = "夹页排布正常。"

        const val SUG_NONE = "放入夹页后再查看夹页位置。"
        const val SUG_THICKNESS = "确认章节正文已加载，再重新打开书页。"
        const val SUG_INDEX = "在夹页列表中重新选择一张夹页。"
        const val SUG_ILLEGAL = "返回书架重新打开本书。"
        const val SUG_THIN = "减少夹页数量或翻开较厚章节再试。"
        const val SUG_READY = "可以查看夹页伸出与露出角。"

        const val REASON_NONE = "none"
        const val REASON_THICKNESS = "thickness"
        const val REASON_INDEX = "index"
        const val REASON_ILLEGAL = "illegal"
        const val REASON_THIN = "thin"
        const val REASON_OK = "ok"
    }
}
