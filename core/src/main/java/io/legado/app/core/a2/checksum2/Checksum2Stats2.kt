package io.legado.app.core.a2.checksum2

/**
 * 校验和内核画像只读快照。
 *
 * 为什么用不可变快照：对账链路在批量分片过程中持续累加，直接暴露可变字段会让上层读到半更新状态；
 * 取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param rounds 入账轮次
 * @param crcOps CRC32 计算次数
 * @param adlerOps Adler-32 计算次数
 * @param sumOps 累加 / 异或校验次数
 * @param diffOps 差异定位次数
 * @param assumedCount 空输入推定条数
 * @param clampedCount 越界钳制条数（本包当前不落值）
 * @param invalidCount 非法条目条数
 */
data class Checksum2Stats2(
    val rounds: Int,
    val crcOps: Int,
    val adlerOps: Int,
    val sumOps: Int,
    val diffOps: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {
    companion object {
        /** 空基线：计数归零，避免下游对 null 快照拆字段；新建记录器先以此为底。 */
        val Empty: Checksum2Stats2 = Checksum2Stats2(0, 0, 0, 0, 0, 0, 0, 0)
    }
}

/** 可变累加器：运算回执就地上报，取 [snapshot] 冻结一帧；本层只计数，校验归各校验件。 */
class Checksum2Stats2Recorder {

    private var rounds = 0
    private var crc = 0
    private var adler = 0
    private var sum = 0
    private var diff = 0
    private var assumed = 0
    private var clamped = 0
    private var invalid = 0

    /** 上报一次 CRC32 计算。 */
    fun recordCrc(mark: ChecksumMark2) {
        rounds++; crc++; bucket(mark)
    }

    /** 上报一次 Adler-32 计算。 */
    fun recordAdler(mark: ChecksumMark2) {
        rounds++; adler++; bucket(mark)
    }

    /** 上报一次累加 / 异或校验。 */
    fun recordSum(mark: ChecksumMark2) {
        rounds++; sum++; bucket(mark)
    }

    /** 上报一次差异定位。 */
    fun recordDiff(mark: ChecksumMark2) {
        rounds++; diff++; bucket(mark)
    }

    private fun bucket(mark: ChecksumMark2) {
        when (mark) {
            ChecksumMark2.ASSUMED -> assumed++
            ChecksumMark2.CLAMPED -> clamped++
            ChecksumMark2.INVALID -> invalid++
            ChecksumMark2.PLAIN -> Unit
        }
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): Checksum2Stats2 = Checksum2Stats2(
        rounds = rounds,
        crcOps = crc,
        adlerOps = adler,
        sumOps = sum,
        diffOps = diff,
        assumedCount = assumed,
        clampedCount = clamped,
        invalidCount = invalid,
    )
}
