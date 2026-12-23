package io.legado.app.core.data.progsync

/**
 * 阅读进度云同步 · 四类同步条目的封闭分型（纯 JVM 内核，零平台依赖）。
 *
 * 〔口径回源〕规格《落文-原文-03-阅读进度云同步》第 12–15 行：进度三元组、生字本全量、
 * 画板全量、书签 / 高亮。每条条目都带稳定身份 [entryId] 与最后修改时间戳 [lastModified]，
 * 供 [ProgSyncLww] 按「晚覆盖早」裁决。
 *
 * 〔身份口径〕[entryId] 在同一类别内唯一标识一条记录；由业务主键派生，不依赖枚举序号。
 * 合并时同 [entryId] 的本地 / 远端两条才进 LWW 裁决，不同 [entryId] 互不覆盖。
 *
 * 〔向前兼容〕每条条目保留 [extras]：解码时遇到本版本不认识的字段原样收进 [extras]，回写
 * 时再原样带出去；旧版本设备不认识的新字段不会在往返中丢失。
 */
sealed interface ProgSyncEntry {

    /** 类别内稳定身份键；同键条目才参与冲突裁决。 */
    val entryId: String

    /** 最后修改时间戳（epoch 毫秒）；LWW 主裁决键。非法（≤0）由裁决器按最旧一侧兜底处理。 */
    val lastModified: Long

    /** 本版本未识别的附加字段；向前兼容保留，序列化往返不丢。 */
    val extras: Map<String, Any?>

    /**
     * 参与内容哈希的规范化主体字段（不含 [lastModified] / [entryId] / [extras]）。
     *
     * 为什么不含时间戳：同刻兜底比的是「内容是否相同 / 哪份内容」，时间戳本身不进哈希，
     * 否则两条同内容记录只因时间戳字段参与就会得出不同摘要，失去兜底意义。
     */
    fun bodyCanonical(): Map<String, Any?>
}

/** 阅读进度条目：bookId + chapterId + 字符偏移（规格第 12 行）。 */
data class ReadProgressEntry(
    val bookId: String,
    val chapterId: String,
    val chapterIndex: Int,
    val charOffset: Int,
    val bookName: String? = null,
    val author: String? = null,
    override val lastModified: Long,
    override val extras: Map<String, Any?> = emptyMap(),
) : ProgSyncEntry {

    override val entryId: String get() = bookId

    override fun bodyCanonical(): Map<String, Any?> = linkedMapOf(
        "bookId" to bookId,
        "chapterId" to chapterId,
        "chapterIndex" to chapterIndex,
        "charOffset" to charOffset,
        "bookName" to bookName,
        "author" to author,
    )
}

/**
 * 生字本条目（vocab_log 全量 JSON，规格第 13 行）。
 *
 * 注意：vocab_log 表在本基线尚未建表，本条目只是未来落库后的线协议形状；取数端口见
 * `port/VocabLogSource.kt`，本单不建 Room 表 / DAO。
 */
data class VocabLogEntry(
    val word: String,
    val bookId: String,
    val chapterId: String? = null,
    val definition: String? = null,
    val note: String? = null,
    val createdAt: Long,
    override val lastModified: Long,
    override val extras: Map<String, Any?> = emptyMap(),
) : ProgSyncEntry {

    override val entryId: String get() = "$bookId/$word"

    override fun bodyCanonical(): Map<String, Any?> = linkedMapOf(
        "word" to word,
        "bookId" to bookId,
        "chapterId" to chapterId,
        "definition" to definition,
        "note" to note,
        "createdAt" to createdAt,
    )
}

/**
 * 画板批注条目（InkPage 全量 JSON，规格第 14 行）。
 *
 * 注意：InkPage 表在本基线尚未建表，本条目只是未来落库后的线协议形状；取数端口见
 * `port/InkPageSource.kt`，本单不建 Room 表 / DAO。[strokesJson] 存笔迹内容的原始 JSON 串，
 * 本层不解析笔迹几何，只做整段透传与裁决。
 */
data class InkPageEntry(
    val pageId: String,
    val bookId: String,
    val chapterId: String? = null,
    val strokesJson: String,
    override val lastModified: Long,
    override val extras: Map<String, Any?> = emptyMap(),
) : ProgSyncEntry {

    override val entryId: String get() = pageId

    override fun bodyCanonical(): Map<String, Any?> = linkedMapOf(
        "pageId" to pageId,
        "bookId" to bookId,
        "chapterId" to chapterId,
        "strokesJson" to strokesJson,
    )
}

/** 书签 / 高亮条目的细分标记；线协议字符串稳定，不用枚举序号。 */
enum class ProgMarker(val wireId: String) {
    BOOKMARK("bookmark"),
    HIGHLIGHT("highlight");

    companion object {
        fun fromWireId(id: String?): ProgMarker? = entries.firstOrNull { it.wireId == id }
    }
}

/**
 * 书签 / 高亮条目（规格第 15 行）。两类标记共用一个载荷类别，用 [marker] 细分。
 *
 * [chapterPos] 为起偏移；[chapterPosEnd] 为高亮止偏移，书签可置 `null`。[text] 为选中原文，
 * [note] 为手写批注，[styleJson] 为高亮样式原始 JSON 串（本层不解析）。
 */
data class BookmarkHighlightEntry(
    val marker: ProgMarker,
    val bookId: String,
    val chapterId: String,
    val chapterPos: Int,
    val chapterPosEnd: Int? = null,
    val text: String,
    val note: String? = null,
    val styleJson: String? = null,
    override val lastModified: Long,
    override val extras: Map<String, Any?> = emptyMap(),
) : ProgSyncEntry {

    override val entryId: String
        get() = "${marker.wireId}|$bookId|$chapterId|$chapterPos"

    override fun bodyCanonical(): Map<String, Any?> = linkedMapOf(
        "marker" to marker.wireId,
        "bookId" to bookId,
        "chapterId" to chapterId,
        "chapterPos" to chapterPos,
        "chapterPosEnd" to chapterPosEnd,
        "text" to text,
        "note" to note,
        "styleJson" to styleJson,
    )
}
