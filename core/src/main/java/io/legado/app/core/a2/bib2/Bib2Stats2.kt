package io.legado.app.core.a2.bib2

/**
 * 著录解析内核画像只读快照。
 *
 * 为什么用不可变快照：批量著录对账过程中计数持续累加，直接暴露可变字段会让上层
 * 读到半更新状态；取快照时刻冻结一帧，对账基于同一帧数字。
 *
 * @param rounds 入账轮次
 * @param parsedOps 解析条目次数
 * @param assumedCount 推定态条数（主项齐、次要项缺）
 * @param clampedCount 钳制态条数（分隔符归一后成功）
 * @param invalidCount 非法态条数
 * @param missingFieldCount 累计缺项槽位数
 */
data class Bib2Stats2(
    val rounds: Int,
    val parsedOps: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
    val missingFieldCount: Int,
) {
    companion object {
        /** 空基线：计数归零，避免下游对 null 快照拆字段。 */
        val Empty: Bib2Stats2 = Bib2Stats2(0, 0, 0, 0, 0, 0)
    }
}

/** 可变累加器：解析回执就地上报，取 [snapshot] 冻结一帧；本层只计数，切分归 [BibParser2]。 */
class Bib2Stats2Recorder {

    private var rounds = 0
    private var parsed = 0
    private var assumed = 0
    private var clamped = 0
    private var invalid = 0
    private var missingFields = 0

    /** 上报一次解析回执；[missingCount] 为本条缺项槽位数。 */
    fun record(mark: BibMark2, missingCount: Int) {
        rounds++
        parsed++
        missingFields += missingCount
        when (mark) {
            BibMark2.ASSUMED -> assumed++
            BibMark2.CLAMPED -> clamped++
            BibMark2.INVALID -> invalid++
            BibMark2.PLAIN -> Unit
        }
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): Bib2Stats2 = Bib2Stats2(
        rounds = rounds,
        parsedOps = parsed,
        assumedCount = assumed,
        clampedCount = clamped,
        invalidCount = invalid,
        missingFieldCount = missingFields,
    )
}
