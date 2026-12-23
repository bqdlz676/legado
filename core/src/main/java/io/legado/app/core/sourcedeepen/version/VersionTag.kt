package io.legado.app.core.sourcedeepen.version

/**
 * 规则版本标签（不可变纯数据，纯 JVM，零平台依赖）。
 *
 * 为什么归 core：某条书源规则带什么版本串，是回查键 + 原始字符串的承载；
 * 解析与比较都在 [VersionComparator] 收口，本件不做判读。
 *
 * 〔边界口径〕
 * - [ruleId] 为上层回查键；空白 id 的结构性拦截归比较器，本数据件只做承载。
 * - [raw] 为原始版本串，可能空白、可能含非数字段；原样保留，便于留痕回源。
 */
data class VersionTag(
    /** 规则回查键，确定性回查与坏 id 留痕都用它。 */
    val ruleId: String,
    /** 原始版本串（可能空白 / 非法），原样保留不裁剪。 */
    val raw: String,
)
