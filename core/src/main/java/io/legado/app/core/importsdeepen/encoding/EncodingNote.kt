package io.legado.app.core.importsdeepen.encoding

/**
 * 编码嗅探留痕枚举：命中路数、样本不足、证据不确定各记一笔。
 *
 * 为什么枚举化：留痕项封闭，上层 when 可穷尽；同输入两次调用留痕一致，不引入随机源。
 */
enum class EncodingNote {
    /** 命中 UTF-8 BOM（EF BB BF）。 */
    BOM_UTF8,

    /** 命中 UTF-16 小端 BOM（FF FE）。 */
    BOM_UTF16_LE,

    /** 命中 UTF-16 大端 BOM（FE FF）。 */
    BOM_UTF16_BE,

    /** 无 BOM 下通过 UTF-8 逐字节严格校验。 */
    STRICT_UTF8,

    /** GB18030 双字节区间命中打分。 */
    GB_DOUBLE_BYTE,

    /** 无 BOM UTF-16 零字节奇偶位模式命中。 */
    UTF16_ZERO_BYTE,

    /** 输入为空 / null，无字节可判。 */
    EMPTY_INPUT,

    /** 样本过短，打分置信度封顶并提示样本不足。 */
    SHORT_SAMPLE,

    /** 各路证据都弱，结论不确定，候选按低置信度列出。 */
    UNCERTAIN,
}
