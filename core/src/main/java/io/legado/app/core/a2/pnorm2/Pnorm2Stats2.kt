package io.legado.app.core.a2.pnorm2

/**
 * 路径归一内核画像只读快照：归一轮次、折叠段计数、三态分桶与越根计数。
 *
 * 为什么用不可变快照：归一在导入 / 选书链路持续累加，直接暴露可变字段会让上层
 * 读到半更新状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param normalizeCalls 归一调用总轮次
 * @param dotFolded 被折叠的 `.` 段总数
 * @param parentPopped 被弹出的 `..` 段总数
 * @param blankCompressed 被压缩的空段（重复 / 首尾分隔符）总数
 * @param assumedCount 推定态轮次（空 / 空白输入）
 * @param clampedCount 钳制态轮次（越根夹取）
 * @param invalidCount 非法输入轮次
 * @param escapedRootCount 发生越根夹取的轮次
 */
data class Pnorm2Stats2(
    val normalizeCalls: Long,
    val dotFolded: Long,
    val parentPopped: Long,
    val blankCompressed: Long,
    val assumedCount: Long,
    val clampedCount: Long,
    val invalidCount: Long,
    val escapedRootCount: Long,
) {
    companion object {
        /** 空基线：计数归零，避免下游对 null 快照拆字段。 */
        val Empty: Pnorm2Stats2 = Pnorm2Stats2(0, 0, 0, 0, 0, 0, 0, 0)
    }
}

/**
 * 可变累加器：归一回执就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数；段折叠归 [Pnorm2Fold]，重组规则归 [Pnorm2]。
 */
class Pnorm2Stats2Recorder {

    private var normalizeCalls = 0L
    private var dotFolded = 0L
    private var parentPopped = 0L
    private var blankCompressed = 0L
    private var assumed = 0L
    private var clamped = 0L
    private var invalid = 0L
    private var escapedRoot = 0L

    /** 上报一次归一回执；折叠段计数按折叠结果另行入账。 */
    fun record(result: Pnorm2Result) {
        normalizeCalls++
        if (result.escapedRoot) escapedRoot++
        when (result.mark) {
            Pnorm2Mark.ASSUMED -> assumed++
            Pnorm2Mark.CLAMPED -> clamped++
            Pnorm2Mark.INVALID -> invalid++
            Pnorm2Mark.PLAIN -> Unit
        }
    }

    /** 上报一次段折叠的段级计数。 */
    fun recordFold(outcome: FoldOutcome) {
        dotFolded += outcome.dotCount
        parentPopped += outcome.parentCount
        blankCompressed += outcome.blankCount
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): Pnorm2Stats2 =
        Pnorm2Stats2(
            normalizeCalls = normalizeCalls,
            dotFolded = dotFolded,
            parentPopped = parentPopped,
            blankCompressed = blankCompressed,
            assumedCount = assumed,
            clampedCount = clamped,
            invalidCount = invalid,
            escapedRootCount = escapedRoot,
        )
}
