package io.legado.app.core.importer.model

/**
 * 可识别的书籍格式枚举。
 *
 * 为什么枚举化：格式是后续解析 / 排版引擎分派的键；字符串裸传会让接线层把
 * `text/plain` 与 `.txt` 混为一谈。识别不了落 [Unknown] 而不是抛异常——空数据、
 * 断网、缺后缀是常态，本层只给保守兜底，真实解析失败由执行器端口回报。
 */
enum class ImportFormat {
    /** 纯文本。 */
    Txt,

    /** EPUB（zip 容器 + 书目清单）。 */
    Epub,

    /** PDF 固定版式文档。 */
    Pdf,

    /** MOBI / Mobipocket 电子书。 */
    Mobi,

    /** 扩展名与 MIME 都识别不了；不猜测、不降级到其他格式。 */
    Unknown,
}

/**
 * 识别来源格式：先看扩展名，扩展名缺失或不认识再看 [ImportSource.mimeHint] 兜底；
 * 两者都识别不了返回 [ImportFormat.Unknown]，全程不抛异常。
 *
 * 为什么先看扩展名：本地文件后缀最贴近真实容器（.epub 本质是 zip 包），而系统给的
 * MIME 常是通用 `application/octet-stream`，只能作兜底口径。
 */
fun detect(src: ImportSource): ImportFormat {
    extensionOf(src.uri)?.let { ext -> extFormat(ext)?.let { return it } }
    return mimeFormat(src.mimeHint) ?: ImportFormat.Unknown
}

/** 取 URI 末段扩展名（小写归一）；先剥查询串与片段，无扩展名返回 `null`。 */
private fun extensionOf(uri: String): String? {
    val lastSegment = uri.substringAfterLast('/', uri)
    val bare = lastSegment.substringBefore('?').substringBefore('#')
    val dot = bare.lastIndexOf('.')
    if (dot < 0 || dot == bare.length - 1) return null
    return bare.substring(dot + 1).lowercase()
}

/** 扩展名 → 格式映射；不认识的后缀返回 `null` 交 MIME 兜底。 */
private fun extFormat(ext: String): ImportFormat? = when (ext) {
    "txt" -> ImportFormat.Txt
    "epub" -> ImportFormat.Epub
    "pdf" -> ImportFormat.Pdf
    "mobi" -> ImportFormat.Mobi
    else -> null
}

/** MIME → 格式映射；先剥参数（`;` 之后），通用流类型与不认识的 MIME 返回 `null`。 */
private fun mimeFormat(mime: String): ImportFormat? {
    val normalized = mime.lowercase().trim().substringBefore(';')
    if (normalized.isEmpty()) return null
    return when (normalized) {
        "text/plain" -> ImportFormat.Txt
        "application/epub+zip", "application/epub" -> ImportFormat.Epub
        "application/pdf" -> ImportFormat.Pdf
        "application/x-mobipocket-ebook", "application/vnd.amazon.mobi" -> ImportFormat.Mobi
        else -> null
    }
}
