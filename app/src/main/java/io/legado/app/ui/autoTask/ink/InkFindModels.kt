package io.legado.app.ui.autoTask.ink

import io.legado.app.data.entities.SearchBook

/**
 * 落文 · 零操作自动找书壳 —— 域内偏好键与展示模型。
 *
 * 边界口径：本分区只读 `constant/PreferKey.kt`，不新增其常量；下列键只服务本壳的
 * 频率 / 书源范围 / 仅 Wi-Fi / 自动入架 / 关键词五项本地设置。全 App 唯一的任务总开关
 * 状态仍是既有 `PreferKey.autoTaskService`，本壳不再造第二份总开关。
 */
internal object InkFindPrefs {

    /** 频率档位（存 cron 表达式本身，取值见 [frequencyPresets]）。 */
    const val PREF_FREQUENCY = "inkAutoFindFrequency"

    /** 书源分组范围；空串表示「全部启用书源」，非空为单个分组名（对齐 SearchScope 口径）。 */
    const val PREF_SOURCE_GROUP = "inkAutoFindSourceGroup"

    /** 仅 Wi-Fi / 以太网下才联网找书；移动数据下回落本地缓存。 */
    const val PREF_WIFI_ONLY = "inkAutoFindWifiOnly"

    /** 找到即自动入架；关闭则只留在找书缓存，不写书架。 */
    const val PREF_AUTO_SHELF = "inkAutoFindAutoShelf"

    /** 找书关键词；空串表示未指定（榜单 / 默认推荐接入为遗留点，见交付报告）。 */
    const val PREF_KEYWORD = "inkAutoFindKeyword"

    /**
     * 每轮自动入架上限（条数）。沿用本壳 inkAutoFind* 偏好体系，不另起第二份开关；
     * 取值 ≤0 表示关闭封顶（不限制每轮入架条数），默认见 [DEFAULT_SHELF_LIMIT]。
     */
    const val PREF_SHELF_LIMIT = "inkAutoFindShelfLimit"

    /** 最近找到书目快照在 CacheManager 中的键（离线 / 远程失败时回落此缓存）。 */
    const val CACHE_BOOKS = "inkAutoFindFoundBooks"

    /** 最近一轮找书摘要在 CacheManager 中的键：与书目快照同一缓存通道，只存统计标量与结束原因。 */
    const val CACHE_LAST_ROUND = "inkAutoFindLastRound"
}

/** 每轮入架上限默认值：后台一轮最多新入 5 本，避免搜索结果全量一次性塞进书架。 */
internal const val DEFAULT_SHELF_LIMIT = 5

/**
 * 入架上限档位：展示名 → 条数；0 = 不限制（封顶可关闭）。
 * 顺序即设置弹层顺序，与频率档位同一 ListPickSheet 口径。
 */
internal val shelfLimitPresets: List<Pair<String, Int>> = listOf(
    "3 本" to 3,
    "5 本" to 5,
    "10 本" to 10,
    "不限制" to 0,
)

/** 频率档位：[label] 给设置行展示，[cron] 直接落进内置任务的 cron 字段。 */
internal data class FrequencyPreset(
    val label: String,
    val cron: String,
)

/** 可选频率档位；顺序即设置弹层顺序。cron 为 5 段，口径与 CronSchedule.parse 一致。 */
internal val frequencyPresets: List<FrequencyPreset> = listOf(
    FrequencyPreset("每 30 分钟", "*/30 * * * *"),
    FrequencyPreset("每 1 小时", "0 * * * *"),
    FrequencyPreset("每 6 小时", "0 */6 * * *"),
    FrequencyPreset("每天一次", "0 8 * * *"),
)

/** 内置找书任务固定 id：壳只生成 / 复用这一条规则，老用户手动建的任务不受影响。 */
internal const val BUILTIN_TASK_ID = "ink_auto_find_builtin"

/** 快照最多保留条目数：横向书卷列表只展示最近一批，超出的旧条目先裁掉。 */
internal const val FOUND_SNAPSHOT_LIMIT = 24

/**
 * 一条「最近找到」的书（SearchBook 的可序列化镜像）。
 *
 * 为什么不直接缓存 SearchBook：实体带 Parcelable / IgnoreHtml 等运行时字段，
 * 落 CacheManager JSON 只保留展示与回搜所需的稳定标量，避免把 HTML 大块写进缓存。
 */
internal data class FoundBook(
    val bookUrl: String,
    val origin: String,
    val originName: String,
    val type: Int,
    val name: String,
    val author: String,
    val kind: String?,
    val coverUrl: String?,
    val intro: String?,
    val wordCount: String?,
    val latestChapterTitle: String?,
    val tocUrl: String,
    val variable: String?,
    val time: Long,
) {

    /** 转回 SearchBook：详情页 / 入架都吃既有实体，本壳不自造 Book 写入路径。 */
    fun toSearchBook(): SearchBook = SearchBook(
        bookUrl = bookUrl,
        origin = origin,
        originName = originName,
        type = type,
        name = name,
        author = author,
        kind = kind,
        coverUrl = coverUrl,
        intro = intro,
        wordCount = wordCount,
        latestChapterTitle = latestChapterTitle,
        tocUrl = tocUrl,
        variable = variable,
        time = time,
    )

    companion object {
        fun from(book: SearchBook): FoundBook = FoundBook(
            bookUrl = book.bookUrl,
            origin = book.origin,
            originName = book.originName,
            type = book.type,
            name = book.name,
            author = book.author,
            kind = book.kind,
            coverUrl = book.coverUrl,
            intro = book.intro,
            wordCount = book.wordCount,
            latestChapterTitle = book.latestChapterTitle,
            tocUrl = book.tocUrl,
            variable = book.variable,
            time = book.time,
        )
    }
}

/**
 * 一轮找书的落架摘要：[foundCount] 本轮搜到的本数，[added] 实际入架，[skipped] 重复 / 封顶跳过，
 * [reason] 结束原因（正常出结果 / 离线拦截 / 仅 Wi-Fi 拦截 / 空关键词 / 超时 / 空结果），[finishedAt] 结束时刻。
 */
internal data class FindRoundSummary(
    val foundCount: Int,
    val added: Int,
    val skipped: Int,
    val reason: String,
    val finishedAt: Long,
)

/** 壳页整体状态；纯展示镜像，副作用全部走 [io.legado.app.ui.autoTask.ink.InkFindViewModel]。 */
internal data class InkFindState(
    /** 总开关：读写既有 PreferKey.autoTaskService，全 App 仅此一份任务开关状态。 */
    val masterOn: Boolean = false,
    /** 本轮找书是否在途（只控制文案与按钮态，不画进度百分比堆脸）。 */
    val running: Boolean = false,
    /** 当前是否处于离线 / 仅 Wi-Fi 被拦状态；为真时回落本地缓存并给可读提示。 */
    val offline: Boolean = false,
    /** 上一轮找到的数量（来自快照去重后的条数）。 */
    val lastFoundCount: Int = 0,
    /** 上一轮运行时间戳；0 视为从未运行。 */
    val lastRunAt: Long = 0L,
    /** 最近找到的书卷列表（快照，最新在前）。 */
    val found: List<FoundBook> = emptyList(),
    /** 当前频率 cron；缺省取第一档。 */
    val frequencyCron: String = frequencyPresets.first().cron,
    /** 当前书源分组；空串=全部启用源。 */
    val sourceGroup: String = "",
    val wifiOnly: Boolean = false,
    val autoShelf: Boolean = true,
    /** 每轮入架条数上限；≤0 表示不封顶，默认 [DEFAULT_SHELF_LIMIT]。 */
    val shelfLimit: Int = DEFAULT_SHELF_LIMIT,
    val keyword: String = "",
    /** 可选用书源分组清单（来自启用书源去重）。 */
    val sourceGroups: List<String> = emptyList(),
    /** 可读错误 / 拦截提示；null 表示无提示。 */
    val message: String? = null,
    /** 最近一轮找书摘要（后台 / 手动同一份缓存）；null 视为从未运行。 */
    val lastRound: FindRoundSummary? = null,
) {
    /** 频率档位展示名；cron 命中不到预设时回退原 cron 文本，不让行内出现空白。 */
    val frequencyLabel: String
        get() = frequencyPresets.firstOrNull { it.cron == frequencyCron }?.label
            ?: frequencyCron

    /** 书源范围展示名；空串=全部书源。 */
    val sourceGroupLabel: String
        get() = sourceGroup.ifBlank { "全部书源" }

    /** 入架上限展示名；命中不到预设时，≤0 显示「不限制」，其余回退条数文本。 */
    val shelfLimitLabel: String
        get() = shelfLimitPresets.firstOrNull { it.second == shelfLimit }?.first
            ?: if (shelfLimit <= 0) "不限制" else "$shelfLimit 本"
}
