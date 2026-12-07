package io.legado.app.core.tocindex.jump

/**
 * 定位留痕条目：一次跳转处置的口径快照 + 原因。
 *
 * 为什么留痕：越界夹紧、最近邻回退不静默发生；原值口径完整保留，上层可回显
 * 「请求落点与命中落点的差」，符合不空白态、不丢身份的口径。
 *
 * @param reason 处置原因（中文短句，可直接展示给用户核对）
 * @param detail 补充细节（如请求值、命中值、回退距离），空串表示无补充
 */
data class JumpTrace(
    val reason: String,
    val detail: String,
)

/**
 * 定位结果统计（不可变纯数据）。
 *
 * @param directHits 精确命中次数
 * @param fallbackClampCount 端点夹紧回退次数
 * @param fallbackNearestCount 最近邻回退次数
 * @param emptyCatalogHits 空目录落空态次数
 * @param fallbackDistanceSum 回退距离累计：章节号口径为号差绝对值之和，供上层评估回退幅度
 * @param traces 全部处置留痕，按处置先后排列（确定性顺序，同输入两次调用逐字一致）
 * @param generatedAtMs 定位时刻（毫秒，入参化；本层禁读系统钟）
 */
data class JumpReport(
    val directHits: Int,
    val fallbackClampCount: Int,
    val fallbackNearestCount: Int,
    val emptyCatalogHits: Int,
    val fallbackDistanceSum: Int,
    val traces: List<JumpTrace>,
    val generatedAtMs: Long,
)
