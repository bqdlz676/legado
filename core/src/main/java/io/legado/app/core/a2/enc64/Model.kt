package io.legado.app.core.a2.enc64

/**
 * 编码三态标记（包内自声明，不跨包引用）：
 * - PLAIN：Base64 / URL 安全变体 / Base32 编解码或填充校验正常完成。
 * - ASSUMED：空输入推定态；回执留空串 / 空字节基线，不冒充有效编解码结果。
 * - CLAMPED：本包无越界入参口径，枚举行保留以对齐三态约定，当前不落值。
 * - INVALID：非法条目态；越界字符、填充残缺 / 错位列、长度模数不符，回执占位空串 / 空字节。
 */
enum class EncMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/** 字母表变体：STANDARD 用 '+' '/'；URL_SAFE 用 '-' '_'，可放路径与查询串。 */
enum class EncVariant2 { STANDARD, URL_SAFE }

/** 一次编码回执：编码文本 + 三态标记。 */
data class Encoded2(val text: String, val mark: EncMark2)

/** 一次解码回执：原始字节 + 三态标记。 */
data class Decoded2(val bytes: ByteArray, val mark: EncMark2)
