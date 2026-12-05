package io.legado.app.core.a2.isbn2

/**
 * 书号核验内核画像只读快照。
 *
 * 为什么用不可变快照：对账链路在批量著录过程中持续累加，直接暴露可变字段会让上层
 * 读到半更新状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param rounds 入账轮次
 * @param isbn10Ops ISBN-10 核验次数
 * @param isbn13Ops ISBN-13 核验次数
 * @param issnOps ISSN 核验次数
 * @param assumedCount 推定态条数（缺校验位补全）
 * @param clampedCount 钳制态条数（归一后通过）
 * @param invalidCount 非法态条数
 */
data class Isbn2Stats2(
    val rounds: Int,
    val isbn10Ops: Int,
    val isbn13Ops: Int,
    val issnOps: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {
    companion object {
        /** 空基线：计数归零，避免下游对 null 快照拆字段。 */
        val Empty: Isbn2Stats2 = Isbn2Stats2(0, 0, 0, 0, 0, 0, 0)
    }
}

/** 可变累加器：核验回执就地上报，取 [snapshot] 冻结一帧；本层只计数，校验归 [IsbnValidator2]。 */
class Isbn2Stats2Recorder {

    private var rounds = 0
    private var isbn10 = 0
    private var isbn13 = 0
    private var issn = 0
    private var assumed = 0
    private var clamped = 0
    private var invalid = 0

    /** 上报一次核验回执。 */
    fun record(mark: IsbnMark2, format: IsbnFormat2) {
        rounds++
        when (format) {
            IsbnFormat2.ISBN10 -> isbn10++
            IsbnFormat2.ISBN13 -> isbn13++
            IsbnFormat2.ISSN -> issn++
            IsbnFormat2.UNKNOWN -> Unit
        }
        when (mark) {
            IsbnMark2.ASSUMED -> assumed++
            IsbnMark2.CLAMPED -> clamped++
            IsbnMark2.INVALID -> invalid++
            IsbnMark2.PLAIN -> Unit
        }
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): Isbn2Stats2 = Isbn2Stats2(
        rounds = rounds,
        isbn10Ops = isbn10,
        isbn13Ops = isbn13,
        issnOps = issn,
        assumedCount = assumed,
        clampedCount = clamped,
        invalidCount = invalid,
    )
}
