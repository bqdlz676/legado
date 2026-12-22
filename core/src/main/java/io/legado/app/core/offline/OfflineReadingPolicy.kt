package io.legado.app.core.offline

/**
 * READ-OFFLINE-01 离线 / 弱网 / 可读范围裁决内核。
 *
 * 规格落点（§6.3 READ-OFFLINE-01）：断网打开已下载书显示离线模式可翻页；未下载章节显示可读范围
 * 与重试。断言：断网/弱网/已下载/未下载四象限。kill switch：离线判断失败按「未知」提示重试，不空屏。
 *
 * 基线差距：`InkOfflinePolicy` 已有 None/Retry/ReadingCache/NoCache 四裁决，但缺弱网象限、
 * 整册离线标识与未下载章节可读范围说明。本件把四象限归类、可读范围描述与未知兜底收口为纯内核，
 * 供 `InkOfflinePolicy` 复用。
 *
 * 二阶影响：
 *  - 四象限与翻页权限挂钩：离线有缓存可翻页；离线无缓存给重试，不整页空白；
 *  - 可读范围说明区分「整册已下载」与「仅部分章节缓存」，避免用户误以为全书在手；
 *  - 弱网单独成档：降级到省流模式但不切断阅读，与断网态区分提示。
 */
enum class OfflineQuadrant {

    /** 在线且章节已缓存（正常阅读，可显示缓存标识）。 */
    ONLINE_CACHED,

    /** 在线且章节未缓存（在线拉取，失败给重试）。 */
    ONLINE_UNCACHED,

    /** 离线且章节已缓存（离线模式读缓存，可翻页，不给重试）。 */
    OFFLINE_CACHED,

    /** 离线且章节未缓存（整页空态 + 重试，恢复网络后续读）。 */
    OFFLINE_UNCACHED,

    /** 弱网（2G/3G/高延迟）：省流降级，阅读不切断。 */
    WEAK_NET,

    /** 网络状态未知：兜底提示重试，不空屏。 */
    UNKNOWN,
}

/**
 * 可读范围描述：本章 / 本书哪些章离线可读。
 *
 * @param wholeBookDownloaded 整册是否已下载；true 时全书离线可读。
 * @param cachedChapterCount 已缓存章节数。
 * @param totalChapterCount 总章节数；未知传 0。
 * @param cachedChapterTitles 已缓存章节标题（预览用，上限由调用方夹取）。
 */
data class ReadableRange(
    val wholeBookDownloaded: Boolean,
    val cachedChapterCount: Int,
    val totalChapterCount: Int,
    val cachedChapterTitles: List<String>,
) {

    /** 可读范围说明文案；整册已下载与部分缓存分别成句。 */
    fun describe(): String = when {
        wholeBookDownloaded -> "整册已下载，当前可离线阅读"
        cachedChapterCount > 0 -> "已缓存 ${cachedChapterCount} 章" +
            (if (totalChapterCount > 0) " / 共 ${totalChapterCount} 章" else "")
        else -> "本章尚未下载，联网后可续读"
    }
}

/** 裁决结果：象限 + 可读范围 + 是否可翻页 + 是否给重试。 */
data class OfflineVerdict(
    val quadrant: OfflineQuadrant,
    val range: ReadableRange,
    val canTurnPage: Boolean,
    val retryVisible: Boolean,
    val offlineBanner: String?,
)

/**
 * 离线裁决纯内核：输入网络与缓存事实，输出象限与界面动作。
 * 不查网络、不碰 IO，宿主把观测结果传入即可。
 */
object OfflineReadingPolicy {

    const val BANNER_OFFLINE_CACHE = "离线 · 正在读已缓存的部分"
    const val BANNER_WEAK_NET = "网络较慢，已切换省流阅读"
    const val BANNER_UNKNOWN = "网络状态未知，点击重试"

    /**
     * 四象限裁决。
     *
     * @param online 是否联网；null 表示未知。
     * @param weakNetwork 是否弱网（2G/3G/高延迟）；仅在线时有意义。
     * @param cachedPageCount 本章已缓存页数；0 表示未缓存。
     * @param failed 最近载章是否失败。
     * @param range 可读范围描述。
     */
    fun decide(
        online: Boolean?,
        weakNetwork: Boolean,
        cachedPageCount: Int,
        failed: Boolean,
        range: ReadableRange,
    ): OfflineVerdict {
        val cached = cachedPageCount.coerceAtLeast(0)
        val quadrant = when {
            online == null -> OfflineQuadrant.UNKNOWN
            !online -> if (cached > 0) OfflineQuadrant.OFFLINE_CACHED else OfflineQuadrant.OFFLINE_UNCACHED
            weakNetwork -> OfflineQuadrant.WEAK_NET
            cached > 0 -> OfflineQuadrant.ONLINE_CACHED
            else -> OfflineQuadrant.ONLINE_UNCACHED
        }
        val canTurnPage = quadrant == OfflineQuadrant.ONLINE_CACHED ||
            quadrant == OfflineQuadrant.OFFLINE_CACHED ||
            quadrant == OfflineQuadrant.WEAK_NET
        val retryVisible = when (quadrant) {
            OfflineQuadrant.OFFLINE_UNCACHED,
            OfflineQuadrant.ONLINE_UNCACHED,
            OfflineQuadrant.UNKNOWN -> true
            else -> !failed
        }
        val banner = when (quadrant) {
            OfflineQuadrant.OFFLINE_CACHED -> BANNER_OFFLINE_CACHE
            OfflineQuadrant.WEAK_NET -> BANNER_WEAK_NET
            OfflineQuadrant.UNKNOWN -> BANNER_UNKNOWN
            else -> null
        }
        return OfflineVerdict(quadrant, range, canTurnPage, retryVisible, banner)
    }

    /** 整册离线标识：整册已下载时给离线模式标记，部分缓存不给整册标记。 */
    fun wholeBookOfflineLabel(range: ReadableRange): String? =
        if (range.wholeBookDownloaded) "整册离线" else null
}
