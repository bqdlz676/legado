package io.legado.app.core.imports.sniff

/**
 * 导入可识别格式枚举；UNKNOWN 为兜底态。
 * 为什么必须有兜底枚举：嗅探不出去就落 UNKNOWN 并留原因，禁止抛异常把导入链崩在文件识别上。
 */
enum class FormatKind {
    /** 纯文本。 */
    TXT,

    /** EPUB（zip 容器 + OPF 清单）。 */
    EPUB,

    /** PDF 文档。 */
    PDF,

    /** MOBI（PalmDOC 族，头部偏移 60 处有 MOBI 标识）。 */
    MOBI,

    /** AZW3（亚马逊 Kindle 格式；魔数与 MOBI 同族，以扩展名判定为主）。 */
    AZW3,

    /** 无法判定：扩展名与首字节特征都对不上已知格式。 */
    UNKNOWN,
}
