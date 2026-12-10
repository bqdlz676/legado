package io.legado.app.core.a2.bitpack2

/**
 * 位打包内核画像只读快照。
 *
 * 为什么用不可变快照：打包链路在缓存回填过程中持续读写字段，直接暴露可变字段会让上层读到半更新状态；
 * 取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param rounds 入账轮次
 * @param fieldOps 定长位域读写次数
 * @param intFieldOps 16 / 32 位整数字段读写次数
 * @param varintOps 变长整数编解次数
 * @param assumedCount 空输入推定条数
 * @param clampedCount 越界钳制条数
 * @param invalidCount 非法条目条数
 */
data class BitpackStats2(
    val rounds: Int,
    val fieldOps: Int,
    val intFieldOps: Int,
    val varintOps: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {
    companion object {
        /** 空基线：计数归零，避免下游对 null 快照拆字段；新建记录器先以此为底。 */
        val Empty: BitpackStats2 = BitpackStats2(0, 0, 0, 0, 0, 0, 0)
    }
}

/** 可变累加器：运算回执就地上报，取 [snapshot] 冻结一帧；本层只计数，编解码归 [Bitpack2] / [Varint2]。 */
class BitpackStats2Recorder {

    private var rounds = 0
    private var fields = 0
    private var ints = 0
    private var varints = 0
    private var assumed = 0
    private var clamped = 0
    private var invalid = 0

    /** 上报一次位域读写。 */
    fun recordField(mark: PackMark2) {
        rounds++; fields++; bucket(mark)
    }

    /** 上报一次整数字段读写。 */
    fun recordIntField(mark: PackMark2) {
        rounds++; ints++; bucket(mark)
    }

    /** 上报一次 varint 编解。 */
    fun recordVarint(mark: PackMark2) {
        rounds++; varints++; bucket(mark)
    }

    private fun bucket(mark: PackMark2) {
        when (mark) {
            PackMark2.ASSUMED -> assumed++
            PackMark2.CLAMPED -> clamped++
            PackMark2.INVALID -> invalid++
            PackMark2.PLAIN -> Unit
        }
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): BitpackStats2 = BitpackStats2(
        rounds = rounds,
        fieldOps = fields,
        intFieldOps = ints,
        varintOps = varints,
        assumedCount = assumed,
        clampedCount = clamped,
        invalidCount = invalid,
    )
}
