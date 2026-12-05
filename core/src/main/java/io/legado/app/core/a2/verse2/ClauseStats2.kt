package io.legado.app.core.a2.verse2

/**
 * 分句画像只读快照。
 *
 * 为什么用不可变快照：分句在诗文链路持续运算，直接暴露可变字段会让上层读到半更新
 * 状态；取快照时刻冻结一帧，分型与异常计数基于同一帧数字对账。
 *
 * @param rounds 归算轮次（按篇计）
 * @param clauseCount 累计句数
 * @param fiveCount 五言句数
 * @param sevenCount 七言句数
 * @param otherCount 其他句宽句数
 * @param pairCount 标注出的对仗联数
 * @param strippedAuxCount 累计剥离标点 / 衬字 / 非汉字字符数
 * @param malformedCount 形制不齐句数
 * @param assumedCount 推定态篇数
 * @param clampedCount 钳制态篇数
 * @param invalidCount 非法态篇数
 */
data class ClauseStats2(
    val rounds: Int,
    val clauseCount: Int,
    val fiveCount: Int,
    val sevenCount: Int,
    val otherCount: Int,
    val pairCount: Int,
    val strippedAuxCount: Int,
    val malformedCount: Int,
    val assumedCount: Int,
    val clampedCount: Int,
    val invalidCount: Int,
) {
    companion object {
        /** 空基线：计数归零，避免下游对 null 快照拆字段。 */
        val Empty: ClauseStats2 = ClauseStats2(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0)
    }
}

/**
 * 可变累加器：分句回执就地上报，取 [snapshot] 冻结一帧。
 * 本层只计数；切分与对仗标注归 [ClauseSplitter2]。
 */
class ClauseStats2Recorder {

    private var rounds = 0
    private var clauses = 0
    private var five = 0
    private var seven = 0
    private var other = 0
    private var pairs = 0
    private var aux = 0
    private var malformed = 0
    private var assumed = 0
    private var clamped = 0
    private var invalid = 0

    /** 上报一篇分句回执：句级分型入账，篇级标记按四态分桶。 */
    fun record(report: VerseSplitReport2) {
        rounds += 1
        clauses += report.clauses.size
        report.clauses.forEach { clause ->
            when (clause.widthKind) {
                ClauseWidth2.FIVE -> five += 1
                ClauseWidth2.SEVEN -> seven += 1
                ClauseWidth2.OTHER -> other += 1
            }
            aux += clause.strippedAux
            if (clause.malformed) malformed += 1
        }
        pairs += report.pairs.size
        when (report.mark) {
            ClauseMark2.PLAIN -> Unit
            ClauseMark2.ASSUMED -> assumed += 1
            ClauseMark2.CLAMPED -> clamped += 1
            ClauseMark2.INVALID -> invalid += 1
        }
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): ClauseStats2 = ClauseStats2(
        rounds = rounds,
        clauseCount = clauses,
        fiveCount = five,
        sevenCount = seven,
        otherCount = other,
        pairCount = pairs,
        strippedAuxCount = aux,
        malformedCount = malformed,
        assumedCount = assumed,
        clampedCount = clamped,
        invalidCount = invalid,
    )
}
