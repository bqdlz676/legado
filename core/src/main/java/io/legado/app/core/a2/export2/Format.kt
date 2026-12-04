package io.legado.app.core.a2.export2

/**
 * 可导出格式：纯文本 / 电子书容器 / 标记文档。
 *
 * 为什么格式单独成枚举：导出支路后续可能加 HTML、PDF 等形态，按枚举收口可避免
 * 字符串比较散落在各上层调用点。
 */
enum class ExportFormat {
    /** 纯文本，无容器结构要求。 */
    TXT,

    /** 电子书容器，强制要求书名与作者元数据。 */
    EPUB,

    /** 标记文档，正文按标记语法落盘。 */
    MD,
}

/**
 * 格式解析回执。
 *
 * 为什么保留原始串与 invalid 标记：未知格式不能静默吞掉，上层需要知道请求串没被
 * 识别，统计与排障都要回到原始输入；回落 TXT 是兜底行为，必须与合法 TXT 区分开。
 *
 * @param format 解析后实际采用的格式；未知型回落 TXT
 * @param invalid 原始串未命中任一已知格式
 * @param raw 调用方给来的原始格式串，原样留痕
 */
data class ResolvedFormat(
    val format: ExportFormat,
    val invalid: Boolean,
    val raw: String,
)

/**
 * 导出格式解析：txt/epub/md 三型；未知型判 invalid 回落 txt。
 *
 * 为什么做大小写与空白归一：调用方来源混杂（菜单、命令行、配置串），归一后再比对，
 * 避免 " EPUB " 这类常见写法漏判。
 */
object FormatResolver {

    /**
     * 把请求串解析为导出格式。
     *
     * @param raw 调用方给来的格式标识；空串与未知名均判 invalid
     */
    fun resolve(raw: String): ResolvedFormat {
        val key = raw.trim().lowercase()
        val format = when (key) {
            "txt" -> ExportFormat.TXT
            "epub" -> ExportFormat.EPUB
            "md", "markdown" -> ExportFormat.MD
            else -> return ResolvedFormat(ExportFormat.TXT, invalid = true, raw = raw)
        }
        return ResolvedFormat(format, invalid = false, raw = raw)
    }
}

/**
 * 书籍元数据原始值：书名与作者均可为空，由填充层决定兜底口径。
 *
 * @param title 书名；null 或空白视为缺失
 * @param author 作者；null 或空白视为缺失
 */
data class BookMeta(
    val title: String?,
    val author: String?,
)

/**
 * 元数据填充回执。
 *
 * 为什么把兜底字段名列入 appliedDefaults：哪几项被默认值顶替必须可追溯，
 * 否则后续读者分不清元数据是原书自带还是兜底补的；留痕供上层在导出清单中注明。
 *
 * @param metaMissing 仅 EPUB 缺元数据时为 true；txt/md 不强制元数据
 * @param title 填充后的书名
 * @param author 填充后的作者
 * @param appliedDefaults 被默认值顶替的字段名（"title" / "author"）
 */
data class MetaResolution(
    val metaMissing: Boolean,
    val title: String,
    val author: String,
    val appliedDefaults: List<String>,
)

/**
 * 元数据兜底填充：EPUB 缺元数据标 metaMissing 并补默认值留痕。
 *
 * 为什么默认值只在 EPUB 路径强制：txt/md 正文可读即可，元数据缺失不阻断导出；
 * EPUB 容器无书名作者会在阅读器侧显示异常，故对 EPUB 单独收紧。
 */
object MetadataFiller {

    /** 书名缺失时的兜底称谓。 */
    const val DEFAULT_TITLE = "未命名"

    /** 作者缺失时的兜底称谓。 */
    const val DEFAULT_AUTHOR = "佚名"

    /**
     * 填充一次导出元数据。
     *
     * @param meta 原始元数据
     * @param format 解析后的导出格式；仅 EPUB 触发 metaMissing 标记
     */
    fun fill(meta: BookMeta, format: ExportFormat): MetaResolution {
        val missingTitle = meta.title.isNullOrBlank()
        val missingAuthor = meta.author.isNullOrBlank()
        val appliedDefaults = mutableListOf<String>()

        val title = if (missingTitle) {
            appliedDefaults += "title"
            DEFAULT_TITLE
        } else {
            meta.title!!.trim()
        }
        val author = if (missingAuthor) {
            appliedDefaults += "author"
            DEFAULT_AUTHOR
        } else {
            meta.author!!.trim()
        }

        val metaMissing = format == ExportFormat.EPUB && (missingTitle || missingAuthor)
        return MetaResolution(
            metaMissing = metaMissing,
            title = title,
            author = author,
            appliedDefaults = appliedDefaults,
        )
    }
}
