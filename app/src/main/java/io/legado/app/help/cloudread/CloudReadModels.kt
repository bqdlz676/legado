package io.legado.app.help.cloudread

import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
/**
 * Y-03 阅读进度云同步 · 纯 JVM 数据契约（规格 §1「阅读进度云同步」，原文-03:5-24）。
 *
 * 本包不持 Android / Room / Compose 句柄，编解码与裁决可在宿主 JVM 单测直接验收；
 * Android 采集 / 落库 / 联网侧效收口在 [CloudReadSync]。
 */

/** 触发同步的时机（规格 §1「同步时机」：读完一章 / App 切后台 / 手动）。 */
enum class SyncReason {
    /** 读完一章（章节边界）自动推一次。 */
    CHAPTER_END,

    /** App 切后台推一次。 */
    BACKGROUND,

    /** 手动触发（设置页「立即同步」）。 */
    MANUAL,
}

/** 阅读进度条目：bookId（书名 + 作者）+ chapterId（章节序号）+ 字符偏移。 */
data class ProgressEntry(
    val bookName: String = "",
    val bookAuthor: String = "",
    val chapterIndex: Int = 0,
    val chapterPos: Int = 0,
    val chapterTitle: String = "",
    val modifiedAt: Long = 0L,
)

/** 生字本条目（对齐 [io.legado.app.help.bubble.NotebookStore.Entry]）。 */
data class NotebookEntry(
    val token: String = "",
    val bookName: String = "",
    val chapterTitle: String = "",
    val modifiedAt: Long = 0L,
)

/** 书摘 / 文字备忘条目（对齐 BookMemo 实体）。 */
data class MemoEntry(
    val bookUrl: String = "",
    val content: String = "",
    val modifiedAt: Long = 0L,
)

/** 书签条目（对齐 Bookmark 实体）。 */
data class BookmarkEntry(
    val time: Long = 0L,
    val bookName: String = "",
    val bookAuthor: String = "",
    val chapterIndex: Int = 0,
    val chapterPos: Int = 0,
    val chapterName: String = "",
    val bookText: String = "",
    val content: String = "",
)

/** 高亮条目（对齐 BookHighlight 实体）。 */
data class HighlightEntry(
    val time: Long = 0L,
    val bookUrl: String = "",
    val chapterUrl: String = "",
    val bookName: String = "",
    val bookAuthor: String = "",
    val chapterIndex: Int = 0,
    val chapterPos: Int = 0,
    val chapterPosEnd: Int = 0,
    val layoutTitleLength: Int = -1,
    val chapterName: String = "",
    val bookText: String = "",
    val style: String = "",
    val note: String = "",
    val color: Int = 0,
)

/**
 * 画板批注条目（预留槽位）。基线 43ebc9abd 尚无落库的画板批注表；当前版本该列表恒为空，
 * 编解码契约先行冻结，未来批注表落地后由采集层填充，无需再改载荷结构。
 */
data class InkAnnotationEntry(
    val id: String = "",
    val bookUrl: String = "",
    val chapterTitle: String = "",
    val payloadRef: String = "",
    val modifiedAt: Long = 0L,
)

/**
 * 云同步统一载荷：四类清单（+预留画板）合一打包成单个 JSON 文件。
 *
 * 合一理由（对照规格「分文件或合一」自选口径）：四类数据同生共死，一次往返即可整体裁决；
 * 分文件需要多次 PROPFIND/GET，且跨文件无法用一个时间戳判定整包新旧；清单体量为纯文本，
 * 单文件体积可控。远端文件名固定为 `cloud-read.json`（见 [CloudReadSync]）。
 */
data class CloudReadPayload(
    val schemaVersion: Int = SCHEMA_VERSION,
    /** 整包最后修改时间戳（毫秒）= 各条目时间戳最大值；空包为 0。 */
    val modifiedAt: Long = 0L,
    val progress: List<ProgressEntry> = emptyList(),
    val notebook: List<NotebookEntry> = emptyList(),
    val memos: List<MemoEntry> = emptyList(),
    val bookmarks: List<BookmarkEntry> = emptyList(),
    val highlights: List<HighlightEntry> = emptyList(),
    val inkAnnotations: List<InkAnnotationEntry> = emptyList(),
) {

    companion object {
        const val SCHEMA_VERSION = 1

        private val gson = Gson()

        /** 编码：载荷 → JSON 字符串；空列表正常序列化。 */
        fun encode(payload: CloudReadPayload): String = gson.toJson(payload)

        /**
         * 解码：JSON 字符串 → 载荷。空白串 / JSON 损坏 / 结构不符一律返回 null；
         * 兜底由裁决层按「远端空」处理，解码路径不抛异常到调用方。
         */
        fun decode(json: String?): CloudReadPayload? {
            if (json.isNullOrBlank()) return null
            return runCatching {
                gson.fromJson<CloudReadPayload>(json, object : TypeToken<CloudReadPayload>() {}.type)
            }.getOrNull()
        }
    }
}
