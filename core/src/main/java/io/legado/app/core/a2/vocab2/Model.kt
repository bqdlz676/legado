package io.legado.app.core.a2.vocab2

/**
 * 词表裁剪三态标记（包内自声明，不跨包引用）：
 * - PLAIN：条目频次 / 长度 / 覆盖率均在规范口径内，裁剪无推定、钳制、非法情形。
 * - ASSUMED：空输入推定态；词表为空时回执留基线空表，不冒充有效裁剪结果。
 * - CLAMPED：参数钳制态；阈值 / 覆盖率 / 惩罚指数越界被钳到合法区间后再裁剪，回执附钳制后口径。
 * - INVALID：非法条目态；空词、负频次被判非法剔除，回执留痕不计入保留表。
 */
enum class VocabMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/** 裁剪剔除原因，按裁剪口径分桶对账。 */
enum class CutReason2 { THRESHOLD, COVERAGE, LENGTH, INVALID }

/** 词表条目：词形 + 频次（出现次数）。 */
data class VocabEntry2(val term: String, val freq: Int)

/** 被剔除条目 + 剔除原因； dropped 留痕便于回源复核，不回写原表。 */
data class VocabDropped2(val term: String, val freq: Int, val reason: CutReason2)

/**
 * 一次裁剪结果快照（只读）。
 *
 * @param kept 保留条目，按惩罚得分 / 频次降序、同键按词形升序
 * @param dropped 剔除条目，附剔除原因
 * @param beforeCount 裁剪前条目数
 * @param afterCount 裁剪后条目数
 * @param beforeTokens 裁剪前频次合计（负频次记 0，用于对账分母）
 * @param afterTokens 裁剪后频次合计
 * @param coverageKept 保留覆盖率 = afterTokens / beforeTokens；beforeTokens 为 0 时记 0.0
 * @param mark 三态标记
 */
data class VocabPruneResult2(
    val kept: List<VocabEntry2>,
    val dropped: List<VocabDropped2>,
    val beforeCount: Int,
    val afterCount: Int,
    val beforeTokens: Int,
    val afterTokens: Int,
    val coverageKept: Double,
    val mark: VocabMark2,
)
