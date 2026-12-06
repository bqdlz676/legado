package io.legado.app.core.imports.sniff

/**
 * 嗅探留痕枚举：记录结论是扩展名命中、魔数命中还是二者印证/冲突。
 * 为什么用枚举：与 [FormatKind] 同理，可断言、可枚举，避免自由文本留痕漂移。
 */
enum class SniffNote {
    /** 扩展名命中已知格式。 */
    ExtMatched,

    /** 首字节魔数命中已知格式。 */
    MagicMatched,

    /** 扩展名与魔数结论一致，互相印证。 */
    ExtMagicConsistent,

    /** 扩展名与魔数结论冲突，本批按内容魔数优先。 */
    ExtMagicConflict,

    /** 缺扩展名。 */
    NoExtension,

    /** 缺文件头字节。 */
    NoHeadBytes,

    /** 魔数未识别。 */
    UnknownMagic,
}
