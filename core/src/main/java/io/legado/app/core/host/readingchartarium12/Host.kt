package io.legado.app.core.host.readingchartarium12

// 域内阈值、容量与换算系数：const 只允许出现在顶层 / 命名对象 / companion，
// 不能挂在类实例作用域；这些常量仅此文件使用，故提为顶层 private const。
private const val RING_SIZE: Int = 4
private const val SHEETS_MIN: Int = 0
private const val SHEETS_MAX: Int = 40
private const val MILLIS_PER_SHEET: Int = 250

/**
 * 四格环形缓冲宿主：纯 JVM 状态机，无时钟、无随机、无平台类型。
 *
 * 机制：固定 4 格（初始全 0），游标 cursor 从 0 起；每次 push 把 sampleMilli
 * 写入 buf[cursor]，cursor+1；cursor 到达 4 时置 0 且 wrapCount+1。
 * sumMilli = 四格之和（空格按 0 计），scoreMilli = sumMilli / 4（整除）。
 */
class SheetRingHost {

    private var model: SheetRingModel = SheetRingModel()
    private val stats: SheetRingStats = SheetRingStats()
    private val buf: IntArray = IntArray(RING_SIZE)
    private var cursor: Int = 0
    private var wrapCount: Int = 0
    private var lastSample: Int = 0

    /** 对外只读快照；键序：样本毫秒、游标、环绕计数、四格之和、整除均分。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "sampleMilli" to lastSample,
        "cursor" to cursor,
        "wrapCount" to wrapCount,
        "sumMilli" to sumMilli(),
        "scoreMilli" to scoreMilli(),
    )

    /** 累计统计只读快照。 */
    fun statsSnapshot(): Map<String, Int> = mapOf(
        "eventTotal" to stats.eventTotal,
        "sheetsClampCount" to stats.sheetsClampCount,
        "successCount" to stats.successCount,
        "resetCount" to stats.resetCount,
    )

    /** 当前不可变状态。 */
    fun state(): SheetRingModel = model

    /** 投递一个事件；eventTotal 先记。 */
    fun dispatch(event: SheetRingEvent) {
        stats.eventTotal++
        when (event) {
            is SheetRingEvent.Fit -> onFit(event.sheets)
            is SheetRingEvent.Adjust -> onAdjust(event.delta)
            SheetRingEvent.Reset -> onReset()
        }
    }

    private fun onFit(rawSheets: Int) {
        val newSheets = rawSheets.coerceIn(SHEETS_MIN, SHEETS_MAX)
        val clamped = newSheets != rawSheets
        commit(newSheets, clamped)
    }

    private fun onAdjust(delta: Int) {
        val rawSheets = model.sheets + delta
        val newSheets = rawSheets.coerceIn(SHEETS_MIN, SHEETS_MAX)
        val clamped = newSheets != rawSheets
        commit(newSheets, clamped)
    }

    private fun commit(newSheets: Int, clamped: Boolean) {
        if (clamped) {
            stats.sheetsClampCount++
        }
        val sampleMilli = newSheets * MILLIS_PER_SHEET
        buf[cursor] = sampleMilli
        cursor += 1
        if (cursor == RING_SIZE) {
            cursor = 0
            wrapCount += 1
        }
        lastSample = sampleMilli
        model = SheetRingModel(newSheets)
        stats.successCount++
    }

    private fun onReset() {
        for (i in 0 until RING_SIZE) {
            buf[i] = 0
        }
        cursor = 0
        wrapCount = 0
        lastSample = 0
        model = SheetRingModel()
        stats.resetCount++
    }

    private fun sumMilli(): Int = buf[0] + buf[1] + buf[2] + buf[3]

    private fun scoreMilli(): Int = sumMilli() / RING_SIZE

    companion object {
        /** 空基线宿主。 */
        val Empty = SheetRingHost()
    }
}
