package io.legado.app.core.a2.ruleidx2

/**
 * ruleidx2 三态标记（包内自声明，不跨包引用）。
 *
 * 为什么用枚举而不是字符串散点：推定 / 钳制 / 非法三类边界必须在编译期被穷尽检查，
 * 上层按态分支时不会漏掉「空条件、越界优先级、并列平局」这类兜底路径。
 */
enum class RuleMark2 {
    /** 正常命中与仲裁，无兜底痕迹。 */
    PLAIN,

    /** 兜底推定态：同优先级同次序并列平局，按入表先后推定保留，口径为推定而非实测胜负。 */
    ASSUMED,

    /** 越界钳制态：优先级越出 [0,100] 夹回端点。 */
    CLAMPED,

    /** 非法输入态：条件表为空、条目 id <0、字段或取值为空；结果不进正式命中口径。 */
    INVALID,
}

/**
 * 规则条目：按条件字段建倒排的最小单元。
 *
 * @param id 条目编号；<0 判非法不入表
 * @param field 条件字段名（入库前 trim）
 * @param value 条件取值（入库前 trim）
 * @param priority 仲裁优先级；越界 [0,100] 夹回
 * @param order 入表次序；同优先级时按次序升序稳定破平
 */
data class RuleEntry2(
    val id: Int,
    val field: String,
    val value: String,
    val priority: Int,
    val order: Int,
)

/**
 * 命中条目回执。
 *
 * @param id 条目编号
 * @param priority 夹回后的生效优先级
 * @param order 入表次序
 * @param mark 三态标记
 */
data class RuleMatch2(
    val id: Int,
    val priority: Int,
    val order: Int,
    val mark: RuleMark2,
)

/**
 * 仲裁回执。
 *
 * @param matches 全部命中条目，按优先级降序、次序升序稳定排定
 * @param winners 最高优先级组的条目编号列表（保序）
 * @param tieGroups 胜者组内并列平局组数（同优先级同次序的不可破平组）
 * @param mark 回执总态：空条件 INVALID；胜者含钳制优先级 CLAMPED；存在未破平平局 ASSUMED；其余 PLAIN
 */
data class RuleVerdict2(
    val matches: List<RuleMatch2>,
    val winners: List<Int>,
    val tieGroups: Int,
    val mark: RuleMark2,
)

/**
 * 建表对账回执。
 *
 * @param total 入表条目总数（含非法）
 * @param valid 实际入表条目数
 * @param invalid 被剔除的非法条目数（负编号 / 空字段 / 空取值）
 * @param clamped 优先级被夹回 [0,100] 的条目数
 */
data class RuleBuild2(
    val total: Int,
    val valid: Int,
    val invalid: Int,
    val clamped: Int,
)
