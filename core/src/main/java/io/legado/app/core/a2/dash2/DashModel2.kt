package io.legado.app.core.a2.dash2

/**
 * 标点规范化种类（包内自声明，不跨包引用）。
 *
 * 为什么按「破折 / 间隔 / 省略 / 重复」分列：四类问题的修复动作不同——
 * 破折补成对、间隔归一字形、省略补成对、重复压上限；混在一类里无法归因回扫。
 */
enum class DashKind2 {
    /** 破折号：`--` 连字补全、单破折补足、超长串压缩 */
    EM_DASH,

    /** 间隔号：`• ・ ∙` 等异写归一中点 `·` */
    INTERPUNCT,

    /** 省略号：`...` / 单 `…` 补足成对 `……` */
    ELLIPSIS,

    /** 重复标点：句末重复超上限压缩为两枚 */
    REPEAT_PUNCT,
}

/**
 * 规范化三态标记（包内自声明）。
 *
 * - [PLAIN] 正常：原文标点规范，未触发启发式改写。
 * - [ASSUMED] 推定：单破折 / 单省略号按语境补足成对，可被上层复核。
 * - [CLAMPED] 钳制：超长串压缩或丢弃了多余字符，其余内容保住。
 * - [INVALID] 非法：空串或纯空白，规范化不可用。
 */
enum class DashMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/**
 * 一条规范化改写回执。
 *
 * @param index 改写起点在原文中的字符下标（含）
 * @param kind 规范化种类
 * @param raw 被改写的原始字形 / 串
 * @param fixed 改写后的成品字形 / 串
 * @param dropped 本次丢弃的多余字符数；未丢弃为 0
 * @param reason 改写口径简述，供上层归因
 */
data class DashRewrite2(
    val index: Int,
    val kind: DashKind2,
    val raw: String,
    val fixed: String,
    val dropped: Int,
    val reason: String,
)

/**
 * 标点规范化回执。
 *
 * @param normalized 规范化后的成品串
 * @param rewrites 改写清单，按出现序保序
 * @param dashPairs 成对对破折号 `——` 计数
 * @param interpuncts 间隔号计数
 * @param ellipses 成对省略号 `……` 计数
 * @param compressedRuns 被压缩的重复标点串个数
 * @param mark 三态标记
 * @param invalid 是否非法输入（空串 / 纯空白）
 */
data class DashReport2(
    val normalized: String,
    val rewrites: List<DashRewrite2>,
    val dashPairs: Int,
    val interpuncts: Int,
    val ellipses: Int,
    val compressedRuns: Int,
    val mark: DashMark2,
    val invalid: Boolean,
)
