package io.legado.app.core.annotate.ranges.clip

/**
 * 全被覆盖留痕条目：旧高亮段被新高亮完整覆盖，原值 + 原因保留备查。
 *
 * 为什么留痕：整段被盖不等于批注可删；旧身份与区间原样存档，上层可据此提示用户
 * 「原批注已被新标记覆盖」，不静默丢段。
 *
 * @param chapterIndex 原段章节序号
 * @param start 原段起点（含）
 * @param end 原段终点（不含）
 * @param noteId 原注 id
 * @param reason 覆盖原因（中文短句）
 */
data class ClipTrace(
    val chapterIndex: Int,
    val start: Int,
    val end: Int,
    val noteId: String,
    val reason: String,
)

/**
 * 裁切统计（不可变纯数据）。
 *
 * @param inputOldCount 入参旧高亮段数
 * @param inputFreshCount 入参新高亮段数
 * @param survivorCount 裁切后存活旧段片数（一条旧段裂成多片按片计数）
 * @param coveredCount 全被覆盖的旧段数
 * @param splitCount 被裁成两片及以上的旧段条数（裂片总数超出旧段数的部分口径见内核）
 * @param freshZeroIgnored 新高亮归一后零长被忽略的条数
 * @param traces 全被覆盖留痕清单，按旧段入参先后排列（确定性顺序）
 */
data class ClipReport(
    val inputOldCount: Int,
    val inputFreshCount: Int,
    val survivorCount: Int,
    val coveredCount: Int,
    val splitCount: Int,
    val freshZeroIgnored: Int,
    val traces: List<ClipTrace>,
)
