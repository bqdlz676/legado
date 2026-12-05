package io.legado.app.core.a2.enc64

/**
 * 编码内核画像只读快照。
 *
 * 为什么用不可变快照：编码链路在批量附件 / 分片预处理过程中持续编解码，直接暴露可变字段会让上层读到半更新状态；
 * 取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param rounds 入账轮次
 * @param b64Ops Base64（含 URL 安全变体）编解码次数
 * @param b32Ops Base32 编解码次数
 * @param padOps 填充校验次数
 * @param assumedCount 空输入推定条数
 * @param clampedCount 越界钳制条数（本包当前不落值）
 * @param invalidCount 非法条目条数
 */
data class Enc64Stats2(
    val rounds: Int,
    val b64Ops: Int,
    val b32Ops: Int,
    val padOps: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {
    companion object {
        /** 空基线：计数归零，避免下游对 null 快照拆字段；新建记录器先以此为底。 */
        val Empty: Enc64Stats2 = Enc64Stats2(0, 0, 0, 0, 0, 0, 0)
    }
}

/** 可变累加器：运算回执就地上报，取 [snapshot] 冻结一帧；本层只计数，编码归各编码件。 */
class Enc64Stats2Recorder {

    private var rounds = 0
    private var b64 = 0
    private var b32 = 0
    private var pad = 0
    private var assumed = 0
    private var clamped = 0
    private var invalid = 0

    /** 上报一次 Base64 / URL 安全变体编解码。 */
    fun recordB64(mark: EncMark2) {
        rounds++; b64++; bucket(mark)
    }

    /** 上报一次 Base32 编解码。 */
    fun recordB32(mark: EncMark2) {
        rounds++; b32++; bucket(mark)
    }

    /** 上报一次填充校验。 */
    fun recordPad(mark: EncMark2) {
        rounds++; pad++; bucket(mark)
    }

    private fun bucket(mark: EncMark2) {
        when (mark) {
            EncMark2.ASSUMED -> assumed++
            EncMark2.CLAMPED -> clamped++
            EncMark2.INVALID -> invalid++
            EncMark2.PLAIN -> Unit
        }
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): Enc64Stats2 = Enc64Stats2(
        rounds = rounds,
        b64Ops = b64,
        b32Ops = b32,
        padOps = pad,
        assumedCount = assumed,
        clampedCount = clamped,
        invalidCount = invalid,
    )
}
