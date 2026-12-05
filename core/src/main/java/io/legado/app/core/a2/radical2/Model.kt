package io.legado.app.core.a2.radical2

/**
 * 部首笔画索引内核（radical2）辅助件：三态标记、索引条目与区间回执。
 *
 * 为什么部首码与笔画数分开存：部首码是排序主键（字典部首序），笔画数是同部首内的
 * 次键与区间查询口径；混成一个整数会让区间查询被迫反推部首，两个口径互相牵制。
 */

/**
 * 索引条目标记。
 *
 * - PLAIN：字在本部首笔画表内，条目可用。
 * - ASSUMED：汉字在表外，部首与笔画为兜底推定，待上层数据包挂接后回表。
 * - CLAMPED：区间查询下界越负被钳到 0，查询口径仍可用。
 * - INVALID：非汉字输入，或区间上下界倒置，本轮不产出条目。
 */
enum class RadicalMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/**
 * 索引条目：字、部首名、部首码、全字笔画数。
 *
 * @param char 被索引字
 * @param radical 部首名（与部首表一致）
 * @param code 部首码，名次越小字典序越靠前
 * @param strokes 全字笔画数；表外字不进条目，交由上层先过滤
 */
data class RadicalEntry(
    val char: Char,
    val radical: String,
    val code: Int,
    val strokes: Int,
)

/**
 * 单字查部首回执。
 *
 * @param entry 命中条目；表外 / 非法时为 null
 * @param mark 三态标记，见 [RadicalMark2]
 * @param reason 未命中或非法的简短原因，可回查
 */
data class RadicalOutcome(
    val entry: RadicalEntry?,
    val mark: RadicalMark2,
    val reason: String?,
)

/**
 * 笔画区间查询回执。
 *
 * @param entries 落区间内的条目（已按部首码、笔画、码点排序）
 * @param outOfRange 表内未落区间的条目数
 * @param clamped 下界为负被钳到 0
 * @param invalid 上下界倒置，本轮结果为空
 */
data class RadicalRangeResult(
    val entries: List<RadicalEntry>,
    val outOfRange: Int,
    val clamped: Boolean,
    val invalid: Boolean,
)
