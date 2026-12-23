package io.legado.app.core.host.insertsheet

/**
 * 夹页定位宿主（纯 JVM，无 IO、无系统时钟、无协程、无正则、无随机）。
 *
 * 几何口径（按顺序命中即返回）：
 * - 书厚 / 书高 / 探出量为负：进 Failed 态，不做几何推算。
 * - 夹页数非正：进 Empty 态，没有可定位的夹页。
 * - 索引越界（负、大于等于夹页数）：夹紧到 [0, totalSheets-1]，进 Degraded 态。
 * - 槽厚 = 书厚 / 夹页数（整除，夹页数已判正）；槽位起点 = 槽厚 × 夹紧索引。
 * - 纵向位置 = 书高 × 夹紧索引 / 夹页数（整除）。
 * - 夹页探出大于封皮探出即越封皮；越封皮宽度为两者之差，否则记 0。
 */
class InsertsheetHost {

    private val recorder = InsertsheetStatsRecorder()

    private var initialized = false
    private var current: SheetStage = SheetStage.Empty
    private var last: SheetOut = blankState(0L)

    /** 投递一个夹页定位事件，返回定位结果。 */
    fun accept(event: SheetEvent): SheetOut = when (event) {
        is SheetEvent.Place -> place(
            index = event.index,
            totalSheets = event.totalSheets,
            bookThickness = event.bookThickness,
            bookHeight = event.bookHeight,
            sheetProtrude = event.sheetProtrude,
            coverOverhang = event.coverOverhang,
            nowMs = event.nowMs,
        )

        SheetEvent.Reset -> onReset()
    }

    /** 上报索引与书厚等几何量，返回一张夹页的定位结果。 */
    fun place(
        index: Int,
        totalSheets: Int,
        bookThickness: Int,
        bookHeight: Int,
        sheetProtrude: Int,
        coverOverhang: Int,
        nowMs: Long,
    ): SheetOut {
        recorder.recordEvent()
        if (bookThickness < 0 || bookHeight < 0 || sheetProtrude < 0 || coverOverhang < 0) {
            recorder.recordFailed()
            current = SheetStage.Failed
            initialized = true
            last = blankState(nowMs)
            return last
        }
        if (totalSheets <= 0) {
            recorder.recordEmpty()
            current = SheetStage.Empty
            initialized = true
            last = blankState(nowMs)
            return last
        }
        var clampedIndex = index
        val rawOutOfBounds = index < 0 || index >= totalSheets
        if (clampedIndex < 0) {
            clampedIndex = 0
        }
        if (clampedIndex >= totalSheets) {
            clampedIndex = totalSheets - 1
        }
        val slotThickness = bookThickness / totalSheets
        val edgeX = slotThickness * clampedIndex
        val verticalY = bookHeight * clampedIndex / totalSheets
        val beyondCover = sheetProtrude > coverOverhang
        val protrudeWidth = if (beyondCover) sheetProtrude - coverOverhang else 0
        if (beyondCover) {
            recorder.recordBeyondCover()
        }
        if (rawOutOfBounds) {
            recorder.recordDegraded()
            recorder.recordClamped()
            current = SheetStage.Degraded
        } else {
            recorder.recordReady()
            current = SheetStage.Ready
        }
        initialized = true
        last = SheetOut(
            index = clampedIndex,
            edgeX = edgeX,
            verticalY = verticalY,
            slotThickness = slotThickness,
            protrudeWidth = protrudeWidth,
            beyondCover = beyondCover,
            clamped = rawOutOfBounds,
            nowMs = nowMs,
        )
        return last
    }

    /** 当前定位只读结果。 */
    fun state(): SheetOut = last

    /** 当前宿主显式状态。 */
    fun stage(): SheetStage = if (!initialized) SheetStage.Empty else current

    /** 当前累计统计只读快照。 */
    fun stats(): InsertsheetStats = recorder.snapshot()

    private fun onReset(): SheetOut {
        initialized = false
        current = SheetStage.Empty
        last = blankState(0L)
        return last
    }

    private fun blankState(nowMs: Long): SheetOut =
        SheetOut(0, 0, 0, 0, 0, false, false, nowMs)
}
