package io.legado.app.core.a2.seq2

/**
 * 三态标记（包内自声明，不跨包引用）：与既有 a2 各包口径一致。
 *
 * - [PLAIN] 序号合法、编号正常，无推定、钳制、非法情形。
 * - [ASSUMED] 兜底推定态：序列出现回落重启（跨年 / 分卷重置），重启边界按接续推定留痕。
 * - [CLAMPED] 越界钳制态：补零宽度为负，夹回不补零口径。
 * - [INVALID] 非法输入态：序号为负；回执留痕不参与正式编号。
 */
enum class SeqMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/**
 * 编号规则：前缀 + 补零序号 + 后缀。
 *
 * @param prefix 前缀串（可空串）
 * @param suffix 后缀串（可空串）
 * @param width 补零宽度；≤0 表示不补零
 * @param start 序列起始序号（仅作规则留痕，不参与自增状态）
 */
data class SeqRule2(
    val prefix: String,
    val suffix: String,
    val width: Int,
    val start: Long,
)

/**
 * 编号回执条目。
 *
 * @param ordinal 在入表序列中的位置（0 起）
 * @param index 序号值；非法回执回 0
 * @param label 拼好的编号串；非法回执回空串
 * @param mark 三态标记
 */
data class SeqEntry2(
    val ordinal: Int,
    val index: Long,
    val label: String,
    val mark: SeqMark2,
)

/**
 * 序列分析回执。
 *
 * @param entries 按入表顺序保留的条目（含非法留痕）
 * @param gaps 断号区间（闭区间，升序）；相邻有效序号之间的缺号段
 * @param duplicates 重号：序号 -> 入表位置列表，仅收出现 ≥2 次的号
 * @param resets 回落重启位置（入表下标）；后一条 ≤ 前一条即记一次重启
 * @param mark 回执总态：含非法条目标 INVALID；否则含重启标 ASSUMED；其余 PLAIN
 */
data class SeqReport2(
    val entries: List<SeqEntry2>,
    val gaps: List<LongRange>,
    val duplicates: Map<Long, List<Int>>,
    val resets: List<Int>,
    val mark: SeqMark2,
)
