package io.legado.app.core.host.tengweight

/**
 * 纤维双权重排序 · 只读快照。
 * 字段全为 val，构造后不可变；错误路径也产出字段齐全的快照，禁止 null 流出。
 */
data class FiberWeightStats(
    val valid: Boolean,
    val errorCode: WeightErrorCode,
    val scheme: WeightScheme,
    val schemeLabel: String,
    val densityWeight: Double,
    val absorbencyWeight: Double,
    val ranked: List<FiberScore>,
    val totalCount: Int,
    val topK: List<FiberScore>,
    val averageScore: Double,
    val maxScore: Double,
    val minScore: Double,
    val tiedCount: Int,
    val topShare: Double
) {

    companion object {

        /** 空排名快照：未装载条目时的确定初始值。 */
        fun empty(scheme: WeightScheme): FiberWeightStats = FiberWeightStats(
            valid = true,
            errorCode = WeightErrorCode.OK,
            scheme = scheme,
            schemeLabel = scheme.label(),
            densityWeight = scheme.densityWeight,
            absorbencyWeight = scheme.absorbencyWeight,
            ranked = emptyList(),
            totalCount = 0,
            topK = emptyList(),
            averageScore = 0.0,
            maxScore = 0.0,
            minScore = 0.0,
            tiedCount = 0,
            topShare = 0.0
        )

        /** 非法装载快照：排名置空，错误码原样带入。 */
        fun invalid(scheme: WeightScheme, code: WeightErrorCode): FiberWeightStats = FiberWeightStats(
            valid = false,
            errorCode = code,
            scheme = scheme,
            schemeLabel = scheme.label(),
            densityWeight = scheme.densityWeight,
            absorbencyWeight = scheme.absorbencyWeight,
            ranked = emptyList(),
            totalCount = 0,
            topK = emptyList(),
            averageScore = 0.0,
            maxScore = 0.0,
            minScore = 0.0,
            tiedCount = 0,
            topShare = 0.0
        )
    }

    /** 第一名；空排名返回 null，由调用方按空态兜底。 */
    fun champion(): FiberScore? = ranked.firstOrNull()

    /** 排名是否为空；供界面判断是否画空态。 */
    fun isEmpty(): Boolean = ranked.isEmpty()

    /** 指定名次（0 起）的条目；越界返回 null。 */
    fun at(index: Int): FiberScore? = ranked.getOrNull(index)

    /** 得分极差：最高减最低；空排名返回 0。 */
    fun scoreSpread(): Double = if (ranked.isEmpty()) 0.0 else maxScore - minScore

    /** 是否存在并列名次；并列数大于 0 即存在。 */
    fun hasTie(): Boolean = tiedCount > 0

    /** 头名是否独大：占比 > 0.5 视为头部集中。 */
    fun topHeavy(): Boolean = topShare > 0.5
}
