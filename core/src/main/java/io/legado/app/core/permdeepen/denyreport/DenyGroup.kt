package io.legado.app.core.permdeepen.denyreport

/**
 * 合并后的一类被拒原因：编码 + 影响面 + 命中次数 + 说明 + 去重样例。不可变值。
 *
 * 为什么次数与样例分开放：次数供排序与汇总，样例供回源；样例去重不丢场景，
 * 但不重复累计进 [count]。
 */
data class DenyGroup(
    /** 规范原因编码（归一化后）。 */
    val code: String,
    /** 合并后取组内最高影响面权重对应的层。 */
    val surface: ImpactSurface,
    /** 同原因命中次数；按出现次数计，样例去重不影响本计数。 */
    val count: Int,
    /** 人读说明：取组内首条非空白说明。 */
    val message: String,
    /** 去重后的现场样例，保持首见顺序；空白样例不占位。 */
    val samples: List<String>,
)

/**
 * 一轮拒绝原因聚合的只读快照：分组列表 + 一句话汇总 + 总命中数。
 *
 * 为什么汇总句独立成字段：报告层直接展示，不再现场拼串；空集汇总固定为「无需授权」，
 * 保证任何情况下回执都有一句人读结论。
 */
data class DenyReport(
    /** 聚合分组：已按影响面权重 → 次数 → 编码排序。 */
    val groups: List<DenyGroup>,
    /** 一句话人读汇总；空集固定「无需授权」。 */
    val summary: String,
    /** 被拒条目总命中数；空集为 0。 */
    val totalCount: Int,
)
