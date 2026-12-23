package io.legado.app.core.importsdeepen.encoding

/**
 * 编码判定枚举：BOM 可直接定死的三件 + 启发式打分的 GB18030 + 判不出的 UNKNOWN。
 *
 * 为什么枚举化：候选编码是封闭集合，新增编码要先在此登记；裸字符串别名会让上层比较漏路。
 */
enum class EncodingKind(val label: String) {
    /** UTF-8（含带 EF BB BF BOM 与无 BOM 严格校验通过两路）。 */
    UTF8("UTF-8"),

    /** UTF-16 小端（FF FE BOM 或无 BOM 偶位零字节特征）。 */
    UTF16LE("UTF-16LE"),

    /** UTF-16 大端（FE FF BOM 或无 BOM 奇位零字节特征）。 */
    UTF16BE("UTF-16BE"),

    /** GB18030：双字节区间命中启发式打分，不做严格解码。 */
    GB18030("GB18030"),

    /** 证据不足：候选列表里保留一条低置信度 UNKNOWN，供上层回退人工选择。 */
    UNKNOWN("UNKNOWN"),
}
