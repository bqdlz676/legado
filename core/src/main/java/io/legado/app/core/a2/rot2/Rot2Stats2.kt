package io.legado.app.core.a2.rot2

/**
 * 文本置换内核画像只读快照。
 *
 * 为什么用不可变快照：置换链路在批量预处理过程中持续轮转 / 转置，直接暴露可变字段会让上层读到半更新状态；
 * 取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param rounds 入账轮次
 * @param transposeOps 列转置正逆 / 自校验以外的转置次数
 * @param rotateOps 行轮转次数
 * @param roundtripOps 可逆性自校验次数
 * @param assumedCount 空输入推定条数
 * @param clampedCount 越界钳制条数
 * @param invalidCount 非法条目条数
 */
data class Rot2Stats2(
    val rounds: Int,
    val transposeOps: Int,
    val rotateOps: Int,
    val roundtripOps: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {
    companion object {
        /** 空基线：计数归零，避免下游对 null 快照拆字段；新建记录器先以此为底。 */
        val Empty: Rot2Stats2 = Rot2Stats2(0, 0, 0, 0, 0, 0, 0)
    }
}

/** 可变累加器：运算回执就地上报，取 [snapshot] 冻结一帧；本层只计数，置换归 [Transpose2] / [RowRotate2]。 */
class Rot2Stats2Recorder {

    private var rounds = 0
    private var transpose = 0
    private var rotate = 0
    private var roundtrip = 0
    private var assumed = 0
    private var clamped = 0
    private var invalid = 0

    /** 上报一次列转置。 */
    fun recordTranspose(mark: RotMark2) {
        rounds++; transpose++; bucket(mark)
    }

    /** 上报一次行轮转。 */
    fun recordRotate(mark: RotMark2) {
        rounds++; rotate++; bucket(mark)
    }

    /** 上报一次可逆性自校验。 */
    fun recordRoundtrip(mark: RotMark2) {
        rounds++; roundtrip++; bucket(mark)
    }

    private fun bucket(mark: RotMark2) {
        when (mark) {
            RotMark2.ASSUMED -> assumed++
            RotMark2.CLAMPED -> clamped++
            RotMark2.INVALID -> invalid++
            RotMark2.PLAIN -> Unit
        }
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): Rot2Stats2 = Rot2Stats2(
        rounds = rounds,
        transposeOps = transpose,
        rotateOps = rotate,
        roundtripOps = roundtrip,
        assumedCount = assumed,
        clampedCount = clamped,
        invalidCount = invalid,
    )
}
