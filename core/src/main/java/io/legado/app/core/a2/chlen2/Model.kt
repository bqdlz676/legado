package io.legado.app.core.a2.chlen2

/**
 * chlen2 辅助件：三态标记、段落回执、章节回执、均衡方案回执。
 *
 * 本包自声明三态，不跨包引用；与既有 chapter2 / split2 / compute 下的分章实现并存作对照。
 */

/**
 * 三态标记（包内自声明）：
 * - [PLAIN] 切点按字数权重均衡落位，章节均满足最短章约束。
 * - [ASSUMED] 推定态：存在低于最短章约束的章节，已按向前 / 向后合并收口。
 * - [CLAMPED] 钳制态：单段字数即超过目标章长，独立成章后超重。
 * - [INVALID] 非法态：段落表为空、目标章长非正、最短章约束为负、段落字数为负。
 */
enum class ChLen2Probe2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/**
 * 段落回执：以段为最小切点单位，切点永不落在段内。
 *
 * @param index 段落序号（0 起）
 * @param weight 段落字数权重
 */
data class ChLen2Paragraph2(val index: Int, val weight: Int)

/**
 * 章节回执：闭区间段落下标 + 合计权重 + 段落数。
 *
 * @param startIndex 首段序号（0 起，含）
 * @param endIndex 末段序号（含）
 * @param weight 章内段落字数合计
 * @param paragraphCount 章内段落数
 */
data class ChLen2Chapter2(
    val startIndex: Int,
    val endIndex: Int,
    val weight: Int,
    val paragraphCount: Int,
)

/**
 * 均衡方案回执。
 *
 * @param chapters 成章列表（顺序与段落顺序一致）
 * @param targetWeight 目标章长（字数）
 * @param minWeight 最短章约束（字数）
 * @param oversizedCount 超重章数（单章权重 > 目标章长）
 * @param mergedRemainderCount 因最短章约束发生的合并次数（含残章并入前一章）
 * @param mark 整份方案三态标记
 */
data class ChLen2Plan2(
    val chapters: List<ChLen2Chapter2>,
    val targetWeight: Int,
    val minWeight: Int,
    val oversizedCount: Int,
    val mergedRemainderCount: Int,
    val mark: ChLen2Probe2,
)
