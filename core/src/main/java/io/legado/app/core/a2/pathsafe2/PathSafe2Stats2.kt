package io.legado.app.core.a2.pathsafe2

/**
 * 路径安全统计只读快照（不可变纯数据）。
 *
 * 为什么统计与回执分开：回执是一趟归一的即时路径与标记，画像是跨多趟累计的回显
 * （归一几、推定几、夹取几、非法几、逃逸几、剥绝对锚点几、保留名几）；累计过程放
 * [PathSafe2Stats2Recorder]，出账落成快照拷贝，外部拿不到可变状态。
 *
 * @param pathCount 计入路径趟数
 * @param assumedCount 空白推定趟数
 * @param clampedCount 段数 / 总字符夹取趟数
 * @param invalidCount 逃逸非法趟数
 * @param escapedCount 检出越界 `..` 的趟数
 * @param absoluteStrippedCount 剥掉前导斜杠或盘符的趟数
 * @param reservedCount 保留设备名改名段数
 */
data class PathSafe2Stats2(
    val pathCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
    val escapedCount: Int,
    val absoluteStrippedCount: Int,
    val reservedCount: Int,
) {

    companion object {
        /** 空基线：各项归零，避免下游对 null 快照拆字段。 */
        val Empty: PathSafe2Stats2 = PathSafe2Stats2(0, 0, 0, 0, 0, 0, 0)
    }
}

/**
 * 可变累加器：逐趟吃 [PathSafeOutcome]，取 [snapshot] 冻结一帧上报。
 * 不用可变全局单例：每本书 / 每次导入可独立起止，多份记录互不串账。
 */
class PathSafe2Stats2Recorder {

    private var pathCount = 0
    private var assumedCount = 0
    private var clampedCount = 0
    private var invalidCount = 0
    private var escapedCount = 0
    private var absoluteStrippedCount = 0
    private var reservedCount = 0

    /** 上报一趟归一回执；三态单列计数，逃逸、剥离、保留名分别累计。 */
    fun record(outcome: PathSafeOutcome) {
        pathCount++
        when (outcome.mark) {
            PathSafeMark2.ASSUMED -> assumedCount++
            PathSafeMark2.CLAMPED -> clampedCount++
            PathSafeMark2.INVALID -> invalidCount++
            PathSafeMark2.PLAIN -> Unit
        }
        if (outcome.escaped) escapedCount++
        if (outcome.absoluteStripped) absoluteStrippedCount++
        reservedCount += outcome.reservedCleaned
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): PathSafe2Stats2 =
        PathSafe2Stats2(
            pathCount = pathCount,
            assumedCount = assumedCount,
            clampedCount = clampedCount,
            invalidCount = invalidCount,
            escapedCount = escapedCount,
            absoluteStrippedCount = absoluteStrippedCount,
            reservedCount = reservedCount,
        )
}
