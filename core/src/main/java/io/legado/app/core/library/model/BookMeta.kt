package io.legado.app.core.library.model

/**
 * 书籍在书库层的静态元数据快照（纯 JVM 值对象，零平台依赖）。
 *
 * 为什么不做 JSON 解析：本件只承担「字段映射 + 边界校验」，不承担任何序列化/反序列化。
 * 来源 JSON、数据库行、网络 DTO 的解析一律由接线层完成，接线层把已解析的字段填进本对象；
 * core 侧因此不绑定 `org.json`、`kotlinx.serialization` 或任何第三方 JSON 库，纯 JVM 可复用。
 *
 * 字段口径：
 * - [id] 书库内稳定主键，断链检测与重复归并都以它回源。
 * - [title] / [author] 展示与归并用原文；归一化（去空白、全角半角、忽略大小写）在校验层做。
 * - [sourceUrl] 来源站点地址；为空视为断链候选（见 validate 包）。
 * - [coverUrl] 封面地址；允许空串，缺封面由 UI 层兜底占位，本件不判错。
 * - [wordCount] 全文字数；[chapterCount] 章节数；负值无意义，由 [sanitized] 归 0。
 * - [updatedAt] 最后更新时间戳，纯 Long 透传，本件不读取时钟、不做格式化。
 * - [status] 连载状态枚举；`Unknown` 即未知态，跨层桥接若拿到 `null` 由接线层兜底为本态。
 */
data class BookMeta(
    val id: String,
    val title: String,
    val author: String,
    val sourceUrl: String,
    val coverUrl: String,
    val wordCount: Int,
    val chapterCount: Int,
    val updatedAt: Long,
    val status: BookStatus,
) {

    /**
     * 返回一份边界归一化后的副本，不就地改本对象。
     *
     * 兜底口径（不抛异常、不留空白态）：
     * - [wordCount] / [chapterCount] 为负 → 归 0；非负原样保留。
     * - [title] 去首尾空白后为空 → 兜底「未命名」；非空原样保留（含原文空格与全角字符）。
     * - [status] 枚举本身非空；`Unknown` 即未知态，原样保留，不做猜测性改判。
     * - [author] / [sourceUrl] / [coverUrl] 的空值合法性归校验层判定，本件不填默认值。
     */
    fun sanitized(): BookMeta = copy(
        title = title.trim().ifEmpty { DEFAULT_TITLE },
        wordCount = if (wordCount < 0) 0 else wordCount,
        chapterCount = if (chapterCount < 0) 0 else chapterCount,
    )

    private companion object {
        /** 空标题兜底名：展示层与书库清单都能直接回源。 */
        const val DEFAULT_TITLE: String = "未命名"
    }
}

/**
 * 书籍连载状态。枚举封闭，不依赖外部字符串映射；未知一律落 [Unknown]。
 */
enum class BookStatus {
    /** 状态未知：上游未给出或无法识别，展示层按待定处理。 */
    Unknown,

    /** 连载中。 */
    Ongoing,

    /** 已完结。 */
    Completed,

    /** 太监/弃书。 */
    Dropped,
}
