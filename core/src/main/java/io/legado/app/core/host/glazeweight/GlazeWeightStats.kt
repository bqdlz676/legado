package io.legado.app.core.host.glazeweight

// 统计层：只读排序快照；行级分解与批次级汇总同处一件，调用方一次取全。

/**
 * 单行排序结果：rank 从 1 起，score 为加权总分，totalShare 为占总分百分比。
 * 条目内部贡献拆成 yieldPart / gradePart 两段，便于回看分数由哪一维撑起。
 */
data class GlazeWeightRow(
    val rank: Int,
    val batchId: String,
    val count: Int,
    val score: Double,
    val yieldPart: Double,
    val gradePart: Double,
    val yieldShare: Double,
    val gradeShare: Double,
    val totalShare: Double,
    val countShare: Double,
    val tierLabel: String
)

/** 批次排序快照：TopK 行在 rows 里，汇总量在具名字段上。 */
data class GlazeWeightStats(
    /** 判定码：对应 Model 错误码。 */
    val code: GlazeWeightCode = GlazeWeightCode.EMPTY,

    /** 生效权重方案名。 */
    val schemeLabel: String = "",

    /** 参与排序的条目总数。 */
    val entryCount: Int = 0,

    /** 请求的 TopK；大于条目数时按全部条目返回。 */
    val topK: Int = 0,

    /** 全部条目件数总和。 */
    val totalCount: Int = 0,

    /** 全部条目加权总分；全零条目录 0，不除零。 */
    val totalScore: Double = 0.0,

    /** 平均单条得分。 */
    val averageScore: Double = 0.0,

    /** 平均成品率 0..1。 */
    val averageYield: Double = 0.0,

    /** 平均釉面等级 0..100。 */
    val averageGrade: Double = 0.0,

    /** 成品率段总贡献：各条 yieldPart 之和。 */
    val yieldGrandContrib: Double = 0.0,

    /** 等级段总贡献：各条 gradePart 之和。 */
    val gradeGrandContrib: Double = 0.0,

    /** 榜首占总分百分比 0..100。 */
    val topSharePercent: Double = 0.0,

    /** 榜首占比 ≥60% 记集中，提示分数向单批倾斜。 */
    val concentrated: Boolean = false,

    /** 零分条目数。 */
    val zeroScoreCount: Int = 0,

    /** 重复批次号计数；重复键不参与合并，只提示对账风险。 */
    val duplicateIdCount: Int = 0,

    /** 榜首是否唯一领先：第二名分数严格小于榜首。 */
    val leaderUnique: Boolean = false,

    /** 优质条目数：等级 85 以上。 */
    val primeCount: Int = 0,

    /** 合格条目数：等级 60 到 85。 */
    val passCount: Int = 0,

    /** 待整条数：等级 60 以下。 */
    val reworkCount: Int = 0,

    /** 得分极差：榜首与末位分差，反映批次分化程度。 */
    val scoreSpread: Double = 0.0,

    /** 榜首与次名分差；只有一条时记 0。 */
    val leaderGap: Double = 0.0,

    /** 成品率段占总分百分比 0..100。 */
    val yieldGrandShare: Double = 0.0,

    /** 等级段占总分百分比 0..100。 */
    val gradeGrandShare: Double = 0.0,

    /** 权重结构说明：按两套方案标注主导维度。 */
    val weightNote: String = "",

    /** 平均单批次件数：总件数除以条目数。 */
    val averageCount: Double = 0.0,

    /** 两段贡献是否均衡：成品率段与等级段占比差在一成以内记均衡。 */
    val balancedContrib: Boolean = false,

    /** 排序后的 TopK 行，分数降序、并列按批次号升序。 */
    val rows: List<GlazeWeightRow> = emptyList()
) {

    /** 只读快照：列表已在构造时定形，直接回传保证幂等。 */
    fun snapshot(): GlazeWeightStats = this

    companion object {
        /** 空态默认件：供 Failed/Empty 路径回传，杜绝 null。 */
        val Empty: GlazeWeightStats = GlazeWeightStats()
    }
}
