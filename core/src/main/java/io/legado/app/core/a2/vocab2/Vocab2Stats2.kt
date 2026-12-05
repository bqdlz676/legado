package io.legado.app.core.a2.vocab2

/**
 * 词表裁剪内核画像只读快照。
 *
 * 为什么用不可变快照：裁剪链路在阈值 / 覆盖率 / 长词三条口径上持续读写字段，直接暴露
 * 可变字段会让上层读到半更新状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param rounds 入账轮次（三条口径合计）
 * @param thresholdOps 频次阈值裁剪次数
 * @param coverageOps 覆盖率截断次数
 * @param lengthOps 长词硬裁剪次数
 * @param droppedCount 累计剔除条目数
 * @param assumedCount 空输入推定条数
 * @param clampedCount 参数钳制条数
 * @param invalidCount 非法条目条数
 */
data class Vocab2Stats2(
    val rounds: Int,
    val thresholdOps: Int,
    val coverageOps: Int,
    val lengthOps: Int,
    val droppedCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {
    companion object {
        /** 空基线：计数归零，避免下游对 null 快照拆字段；新建记录器先以此为底。 */
        val Empty: Vocab2Stats2 = Vocab2Stats2(0, 0, 0, 0, 0, 0, 0, 0)
    }
}

/** 可变累加器：裁剪回执就地上报，取 [snapshot] 冻结一帧；本层只计数，裁剪归 [VocabPruner2]。 */
class Vocab2Stats2Recorder {

    private var rounds = 0
    private var thresholdOps = 0
    private var coverageOps = 0
    private var lengthOps = 0
    private var dropped = 0
    private var assumed = 0
    private var clamped = 0
    private var invalid = 0

    /** 上报一次阈值裁剪。 */
    fun recordThreshold(mark: VocabMark2, drops: Int) {
        rounds++; thresholdOps++; dropped += drops; bucket(mark)
    }

    /** 上报一次覆盖率截断。 */
    fun recordCoverage(mark: VocabMark2, drops: Int) {
        rounds++; coverageOps++; dropped += drops; bucket(mark)
    }

    /** 上报一次长词裁剪。 */
    fun recordLength(mark: VocabMark2, drops: Int) {
        rounds++; lengthOps++; dropped += drops; bucket(mark)
    }

    private fun bucket(mark: VocabMark2) {
        when (mark) {
            VocabMark2.ASSUMED -> assumed++
            VocabMark2.CLAMPED -> clamped++
            VocabMark2.INVALID -> invalid++
            VocabMark2.PLAIN -> Unit
        }
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): Vocab2Stats2 = Vocab2Stats2(
        rounds = rounds,
        thresholdOps = thresholdOps,
        coverageOps = coverageOps,
        lengthOps = lengthOps,
        droppedCount = dropped,
        assumedCount = assumed,
        clampedCount = clamped,
        invalidCount = invalid,
    )
}
