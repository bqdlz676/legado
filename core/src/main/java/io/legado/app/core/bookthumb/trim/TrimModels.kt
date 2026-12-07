package io.legado.app.core.bookthumb.trim

/**
 * 书签缩略·裁切（trim）子包纯数据模型：引号保留状态、裁切结果与封闭结论。
 *
 * 为什么单列模型件：模型只承载不可变值与封闭分类，不含分支逻辑；与引号判定 /
 * 裁切流程 / 门面分件后，单测可直接构造模型断言。本包类型 FQN 落在
 * `core.bookthumb.trim` 下，与既有正文排版、批注包内的近名裁切件隔离。
 */

/**
 * 引号处理状态：无引号 / 成对保留 / 孤立引号被裁。
 *
 * 为什么枚举而非布尔：三态对应三种可回源口径；新增引号情形先补枚举值，避免把
 * 「成对保留」与「无引号」混成同一个布尔真值。
 */
enum class TrimQuoteState {
    /** 首尾没有引号，或引号已随标点裁掉，不涉及成对判定。 */
    NONE,

    /** 首开尾闭且配对成立：整对引号保留在缩略首尾，内侧标点照常裁切。 */
    PAIRED_KEPT,

    /** 首尾各落一个不配对的孤立引号：按规则裁掉，不留在缩略两端。 */
    UNPAIRED_STRIPPED,
}

/**
 * 一条裁切结果：成品文本、首尾裁掉字符数、引号状态与是否回退原句。
 *
 * @param text 成品；[fallback] 为 true 时即未裁切的原句（全裁空兜底）。
 * @param leadingStripped 首部裁掉的空白 / 标点字符数，供回源核对。
 * @param trailingStripped 尾部裁掉的空白 / 标点字符数。
 * @param quoteState 引号处理状态，见 [TrimQuoteState]。
 * @param fallback 全裁空时回退原句；true 表示成品等于入参原句。
 */
data class TrimOutcome(
    val text: String,
    val leadingStripped: Int,
    val trailingStripped: Int,
    val quoteState: TrimQuoteState,
    val fallback: Boolean,
)

/**
 * 裁切封闭结论：成品成立 / 空原文，两态互斥，禁 `null` 兜底。
 */
sealed interface TrimResult {

    /** 裁切成立：[outcome] 为含引号状态与回退标记的结果。 */
    data class Trimmed(val outcome: TrimOutcome) : TrimResult

    /** 原文为空：无字符可裁；不按空串成品回执。 */
    data class EmptySource(val reason: String) : TrimResult
}
