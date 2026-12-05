package io.legado.app.core.a2.bitfield2

/**
 * 位域画像只读快照。
 *
 * 为什么读 / 写 / 校验分列计数：上层对账要分清位域读出、落盘、全零全一校验
 * 各支路的吞吐与异常分布，混在一个总数里无法定位是读侧还是写侧失衡。
 *
 * @param rounds 累计回执条数
 * @param readCount 读出回执条数
 * @param writeCount 写入回执条数
 * @param checkCount 校验回执条数
 * @param plainCount 正常条目数
 * @param assumedCount 推定条目数（空位域基线）
 * @param clampedCount 钳制条目数（位宽超末尾夹取）
 * @param invalidCount 非法条目数（起始越界 / 位宽小于 1 / 空序列）
 */
data class Bitfield2Stats2(
    val rounds: Int,
    val readCount: Int,
    val writeCount: Int,
    val checkCount: Int,
    val plainCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {

    companion object {
        /** 空基线：各项归零，避免下游对 null 快照拆字段。 */
        val Empty: Bitfield2Stats2 = Bitfield2Stats2(0, 0, 0, 0, 0, 0, 0, 0)

        /** 由各计数直接组帧。 */
        fun snapshot(
            rounds: Int,
            readCount: Int,
            writeCount: Int,
            checkCount: Int,
            plainCount: Int,
            assumedCount: Int,
            clampedCount: Int,
            invalidCount: Int,
        ): Bitfield2Stats2 = Bitfield2Stats2(
            rounds = rounds,
            readCount = readCount,
            writeCount = writeCount,
            checkCount = checkCount,
            plainCount = plainCount,
            assumedCount = assumedCount,
            clampedCount = clampedCount,
            invalidCount = invalidCount,
        )
    }
}

/**
 * 可变累加器：逐份位域回执就地递增，取 [snapshot] 冻结一帧上报。
 * 实例内部可变，不挂全局单例，跨回执互不串账。
 */
class Bitfield2Stats2Recorder {

    private var rounds = 0
    private var readCount = 0
    private var writeCount = 0
    private var checkCount = 0
    private var plainCount = 0
    private var assumedCount = 0
    private var clampedCount = 0
    private var invalidCount = 0

    /** 上报一份读出回执。 */
    fun recordRead(mark: BitMark2) {
        rounds++
        readCount++
        bucket(mark)
    }

    /** 上报一份写入回执。 */
    fun recordWrite(mark: BitMark2) {
        rounds++
        writeCount++
        bucket(mark)
    }

    /** 上报一份校验回执。 */
    fun recordCheck(mark: BitMark2) {
        rounds++
        checkCount++
        bucket(mark)
    }

    private fun bucket(mark: BitMark2) {
        when (mark) {
            BitMark2.PLAIN -> plainCount++
            BitMark2.ASSUMED -> assumedCount++
            BitMark2.CLAMPED -> clampedCount++
            BitMark2.INVALID -> invalidCount++
        }
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): Bitfield2Stats2 = Bitfield2Stats2.snapshot(
        rounds = rounds,
        readCount = readCount,
        writeCount = writeCount,
        checkCount = checkCount,
        plainCount = plainCount,
        assumedCount = assumedCount,
        clampedCount = clampedCount,
        invalidCount = invalidCount,
    )
}
