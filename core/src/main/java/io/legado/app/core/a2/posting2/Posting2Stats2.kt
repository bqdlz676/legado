package io.legado.app.core.a2.posting2

/**
 * 倒排列表内核画像只读快照。
 *
 * 为什么用不可变快照：编解码与集合运算在缓存回填过程中持续读写字段，直接暴露可变
 * 字段会让上层读到半更新状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param rounds 入账轮次（编解码与集合运算合计）
 * @param encodeOps delta 编码次数
 * @param decodeOps delta 解码次数
 * @param intersectOps 求交次数
 * @param unionOps 求并次数
 * @param assumedCount 空表推定条数
 * @param clampedCount 归一钳制条数
 * @param invalidCount 非法条目条数
 */
data class Posting2Stats2(
    val rounds: Int,
    val encodeOps: Int,
    val decodeOps: Int,
    val intersectOps: Int,
    val unionOps: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {
    companion object {
        /** 空基线：计数归零，避免下游对 null 快照拆字段；新建记录器先以此为底。 */
        val Empty: Posting2Stats2 = Posting2Stats2(0, 0, 0, 0, 0, 0, 0, 0)
    }
}

/** 可变累加器：运算回执就地上报，取 [snapshot] 冻结一帧；本层只计数，运算归 [DeltaCodec2] / [PostingKernel2]。 */
class Posting2Stats2Recorder {

    private var rounds = 0
    private var encodeOps = 0
    private var decodeOps = 0
    private var intersectOps = 0
    private var unionOps = 0
    private var assumed = 0
    private var clamped = 0
    private var invalid = 0

    /** 上报一次 delta 编码。 */
    fun recordEncode(mark: PostingMark2) {
        rounds++; encodeOps++; bucket(mark)
    }

    /** 上报一次 delta 解码。 */
    fun recordDecode(mark: PostingMark2) {
        rounds++; decodeOps++; bucket(mark)
    }

    /** 上报一次求交。 */
    fun recordIntersect(mark: PostingMark2) {
        rounds++; intersectOps++; bucket(mark)
    }

    /** 上报一次求并。 */
    fun recordUnion(mark: PostingMark2) {
        rounds++; unionOps++; bucket(mark)
    }

    private fun bucket(mark: PostingMark2) {
        when (mark) {
            PostingMark2.ASSUMED -> assumed++
            PostingMark2.CLAMPED -> clamped++
            PostingMark2.INVALID -> invalid++
            PostingMark2.PLAIN -> Unit
        }
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): Posting2Stats2 = Posting2Stats2(
        rounds = rounds,
        encodeOps = encodeOps,
        decodeOps = decodeOps,
        intersectOps = intersectOps,
        unionOps = unionOps,
        assumedCount = assumed,
        clampedCount = clamped,
        invalidCount = invalid,
    )
}
