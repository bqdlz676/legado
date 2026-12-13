package io.legado.app.ui.main.explore

/**
 * 落文 · 发现页 UI 模型（状态提升，不直接碰 DAO / assets）
 *
 * 主控 merge 时把数据层（书架 books 表 / 分组表 / 书源表）映射成下列列表即可，
 * 本子域只负责排版与动效。任何字段为空都由卡片与空态兜底，不抛异常、不留白。
 */

/** 战役精选横卡 */
data class BattleFeatured(
    val id: String,
    /** 战役名，如「长平之战」 */
    val title: String,
    /** 时期 / 对阵，如「战国 · 秦赵」 */
    val era: String,
    /** 地名，如「长平」 */
    val place: String,
    /** 一句题注 */
    val note: String,
    /** 公元前为负，公元后为正；未知填 0 */
    val year: Int = 0,
    /** campaigns/ 下的战役 key，如 changping；无沙盘留空 */
    val campaignKey: String = "",
    /** 阅读 / 推演进度：-1 表示未开始，0f..1f 为进度 */
    val progress: Float = -1f
)

/** 典籍竖排栅格卡 */
data class ClassicBook(
    val id: String,
    /** 书名（竖排逐字换行显示） */
    val title: String,
    /** 朝代，如「春秋」 */
    val dynasty: String,
    /** 体例 / 流派，如「编年」 */
    val genre: String,
    /** 阅读进度：-1 未读，0f..1f 进度 */
    val progress: Float = -1f
)

/** 典故专题通栏卡 */
data class AllusionTopic(
    val id: String,
    val title: String,
    /** 典故条数；未知传 0，卡片按 0 兜底显示 */
    val allusionCount: Int,
    /** 预览典故名（最多取 4 个上卡） */
    val preview: List<String> = emptyList()
)

// ─────────────────────────── patch217 发现页四区块模型 ───────────────────────────

/**
 * 继续阅读条目：书架里最近在读的一卷。
 *
 * @param bookUrl 书籍唯一标识（books.bookUrl），点击回阅读页时透传。
 * @param title 书名；空白由映射层兜底为「无名卷」。
 * @param author 作者；空白兜底为「佚名」。
 * @param chapterText 当前章标题 / 未起读兜底文案。
 * @param progress 章节口径进度 0f..1f。
 * @param percentText 进度文案：未读 / 百分比。
 * @param latestChapterTime 最近阅读时间戳（毫秒），用于区块内排序。
 */
data class ContinueReadingBook(
    val bookUrl: String,
    val title: String,
    val author: String,
    val chapterText: String,
    val progress: Float,
    val percentText: String,
    val latestChapterTime: Long,
)

/** 分组内的一本书（分组卡封面小图位复用竖排书名小卡，字段只留身份与标题）。 */
data class ShelfGroupBook(
    val bookUrl: String,
    val title: String,
    val author: String,
)

/**
 * 我的分组卡片。
 *
 * @param groupId 分组主键（book_groups.groupId）。
 * @param name 分组名。
 * @param bookCount 分组内藏书数。
 * @param books 分组内最近在读的前若干本，封面小图位展示竖排书名小卡。
 */
data class ShelfGroupCard(
    val groupId: Long,
    val name: String,
    val bookCount: Int,
    val books: List<ShelfGroupBook>,
)

/** 内容库入口可达性：READY 有既有独立页面可跳；GAP 暂无独立宿主，卡片置灰并说明现状落点。 */
enum class LibraryEntryStatus { READY, GAP }

/**
 * 内容库入口卡目标页描述。
 *
 * 密封接口只描述「跳到哪、带什么 extra」，不持有 Context / Intent 实例；
 * 装配层按目标类型拉起既有 Activity。
 */
sealed interface ExploreTarget {

    /** 打开书架书籍阅读页（透传 bookUrl）。 */
    data class Book(val bookUrl: String) : ExploreTarget

    /** 书架管理页（分组落点既有宿主）。 */
    object ShelfManage : ExploreTarget

    /**
     * 既有 Activity 页面。
     *
     * @param activityClass 目标 Activity 类。
     * @param extras 字符串 extra 键值；目录级入口无具体实体时为空。
     * @param intExtras 整型 extra 键值（如 anchorYear / year）。
     */
    data class ActivityTarget(
        val activityClass: Class<*>,
        val extras: Map<String, String> = emptyMap(),
        val intExtras: Map<String, Int> = emptyMap(),
    ) : ExploreTarget

    /**
     * RSS 订阅主界面：壳内二级覆盖层（非独立 Activity），由发现页入口在宿主组合层弹起
     * [io.legado.app.ui.rss.subscribe.RssSubscribeScreen]；不走 [ActivityTarget] 拉起。
     */
    object RssSubscription : ExploreTarget
}

/**
 * 内容库入口卡。
 *
 * @param key 稳定标识（字典 / 地名 / 人物 / 典故 / 名物）。
 * @param title 入口名。
 * @param subtitle 一句副题。
 * @param status READY / GAP。
 * @param target 可达目标；GAP 时为 null，卡片不可点。
 * @param gapNote GAP 现状落点说明文案；READY 时为空。
 */
data class ContentLibraryEntry(
    val key: String,
    val title: String,
    val subtitle: String,
    val status: LibraryEntryStatus,
    val target: ExploreTarget?,
    val gapNote: String = "",
)

/** 书源信息行摘要。 */
data class SourceSummary(
    /** 已启用书源数。 */
    val enabledSourceCount: Int,
    /** 可发现页（enabledExplore）书源数。 */
    val enabledExploreCount: Int,
    /** 已启用书源最近更新时间戳（毫秒）；无记录为 0。 */
    val latestUpdateTime: Long,
)

/**
 * 发现页整体加载态。
 *
 * 六态 + 离线态：默认(Content) / 悬浮 / 按压 / 禁用 / 加载(Loading) / 空数据(Empty) / 离线(Offline)。
 * 悬浮、按压、禁用三态在卡片交互层处理；这里管整页的加载、空、错、离线。
 */
sealed interface ExploreLoadState {

    /** 首屏 / 分区骨架加载中 */
    object Loading : ExploreLoadState

    /** 有数据 */
    data class Content(
        // 既有战役 / 典籍 / 专题三组保留（旧卡片族编排沿用），新四区块字段在其后追加。
        val battles: List<BattleFeatured> = emptyList(),
        val classics: List<ClassicBook> = emptyList(),
        val topics: List<AllusionTopic> = emptyList(),
        /** 继续阅读区块：最近在读的书。 */
        val continueReading: List<ContinueReadingBook> = emptyList(),
        /** 我的分组区块。 */
        val groups: List<ShelfGroupCard> = emptyList(),
        /** 内容库入口区块。 */
        val libraryEntries: List<ContentLibraryEntry> = emptyList(),
        /** 书源信息行摘要。 */
        val sourceSummary: SourceSummary? = null,
    ) : ExploreLoadState

    /** 全部分区都没有数据（兜底空态，不空白不崩溃） */
    object Empty : ExploreLoadState

    /** 数据加载失败，带可重试入口 */
    data class Error(val message: String = "") : ExploreLoadState

    /** 网络断开：保留本地可展示内容，展示离线兜底文案 */
    object Offline : ExploreLoadState
}

/**
 * 继续阅读（最近卷）条目入参。
 *
 * @param title 卷名；空白由映射层兜底「无名卷」。
 * @param bookName 所属书名；空串不占书层级行。
 * @param stamp 阅读进度 / 时间戳文案；未知传空串，卡片按空态兜底。
 */
data class UpdateItemSource(
    val title: String,
    val bookName: String,
    val stamp: String,
)
