package io.legado.app.core.fontsubset.missfall

/**
 * 缺字回落 · 模型（不可变纯数据，纯 JVM）。
 *
 * 〔分工〕本件只在「子集码位集 × 字体覆盖表」之间做缺字与回落裁决；真实字体加载、
 * 覆盖表采集、字形度量归装配层。与 `core.font.FontFallbackResolver` 的整段文本落字裁决
 * 按 FQN 隔离：那件吃正文串、出相邻同字体区间；本件吃码位集、出逐码位回落记录，互不引用。
 */

/**
 * 命中层级：主字体 / 回退名次 / 链尾系统兜底 / 不可覆盖。
 * 层级只表达承接者在链序中的位置，不表达字重或变体是否精确。
 */
sealed class FallbackRank {

    /** 链首（下标 0）：主字体。 */
    data object Primary : FallbackRank()

    /** 链上第 [rank] 个回退（rank ≥ 1，1 即回退1，依此类推）。 */
    data class Fallback(val rank: Int) : FallbackRank()

    /** 链尾系统兜底：链上无人覆盖，经允许后落链尾兜底标识。 */
    data object SystemTail : FallbackRank()

    /** 不可覆盖：链上无人覆盖、兜底亦不可用；须显式列入缺字清单。 */
    data object Unresolved : FallbackRank()

    /** 层级中文标签：主字体 / 回退N / 系统兜底 / 不可覆盖，供诊断与展示直接取用。 */
    val label: String
        get() = when (this) {
            Primary -> "主字体"
            is Fallback -> "回退$rank"
            SystemTail -> "系统兜底"
            Unresolved -> "不可覆盖"
        }
}

/**
 * 单码位回落裁决记录（不可变）。
 *
 * @property codepoint Unicode 码位；一条对应一个完整码位。
 * @property holder 承接字体标识；不可覆盖时为 `null`。
 * @property rank 命中层级，见 [FallbackRank]。
 * @property missing 是否缺字：链上无人覆盖且兜底不可用。
 */
data class MissToken(
    val codepoint: Int,
    val holder: String?,
    val rank: FallbackRank,
    val missing: Boolean,
)

/**
 * 缺字裁决封闭结果（sealed 四态互斥，禁 `null`）。
 * 真实替代字形、字体文件选择不在本件，归装配层与标记件。
 */
sealed class MissVerdict {

    /** 全部码位被链上某字体覆盖，无缺字。 */
    data class AllCovered(val tokens: List<MissToken>) : MissVerdict()

    /** 部分缺字：既有可承接码位，也有缺字码位；[missing] 为未覆盖码位升序清单。 */
    data class PartiallyMissing(val tokens: List<MissToken>, val missing: List<Int>) : MissVerdict()

    /** 全缺：每个码位都不可覆盖；标记留痕时间由标记件以注入时间戳回填 [recordedAtMs]。 */
    data class AllMissing(
        val tokens: List<MissToken>,
        val missing: List<Int>,
        val recordedAtMs: Long,
    ) : MissVerdict()

    /** 数据 / 参数不足：空码位表、空链、标识空白；上层补数据后再裁决，不猜默认字体兜底。 */
    data class InsufficientData(val reason: String) : MissVerdict()

    companion object {
        /** 码位集为空：无码位可裁决。 */
        const val REASON_EMPTY_SET: String = "codepoint-set-empty"

        /** 回落链为空：无可承接字体。 */
        const val REASON_EMPTY_CHAIN: String = "fallback-chain-empty"

        /** 链上字体标识为空白：键字段缺失。 */
        const val REASON_BLANK_HOLDER: String = "holder-id-blank"
    }
}
