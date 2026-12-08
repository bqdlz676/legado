package io.legado.app.core.host.tocbadge

/**
 * 目录徽标模型。纯 JVM 纯数据：按卷内章数、未读章数与缓存状态归约徽标种类与数字，
 * 不触碰 UI、平台类型与系统钟；本包独立声明徽标种类、条目与事件。
 */

/**
 * 徽标输入：一卷的阅读与缓存状态。
 *
 * @property volumeIndex 卷序号。
 * @property totalChapters 卷内章数。
 * @property unreadChapters 未读章数。
 * @property cached 该卷内容是否已缓存。
 */
data class BadgeVolume(
    val volumeIndex: Int,
    val totalChapters: Int,
    val unreadChapters: Int,
    val cached: Boolean,
)

/** 徽标种类：[NONE] 不显示；[UNREAD] 未读数徽标；[DONE] 已读尽；[CACHED] 已缓存且读尽。 */
enum class BadgeKind { NONE, UNREAD, DONE, CACHED }

/**
 * 单卷徽标结果。
 *
 * @property number 徽标数字；仅 [UNREAD] 携带未读数，其余种类为 0。
 */
data class BadgeEntry(
    val volumeIndex: Int,
    val totalChapters: Int,
    val unreadChapters: Int,
    val cached: Boolean,
    val kind: BadgeKind,
    val number: Int,
)

/** 徽标快照。 */
data class BadgeState(val entries: List<BadgeEntry>)

/** 事件封闭集合：迁移规则收口在 [TocBadgeHost]。 */
sealed interface BadgeEvent {
    /** 事件时刻：各分支统一携带，供统计回填最近事件时间。 */
    val nowMs: Long

    /** 装载全卷徽标输入；nowMs 为调用方传入的事件时刻。 */
    data class SetVolumes(val volumes: List<BadgeVolume>, override val nowMs: Long = 0L) : BadgeEvent

    /** 刷新单卷的未读数与缓存状态。 */
    data class RefreshVolume(
        val volumeIndex: Int,
        val unreadChapters: Int,
        val cached: Boolean,
        override val nowMs: Long = 0L,
    ) : BadgeEvent

    /** 目录数据缺失 / 无法装载，落 Failed。 */
    data class DataMissing(val reason: String, override val nowMs: Long = 0L) : BadgeEvent
}

/** 本包内收口标记。[PLAIN] 常规；[CLAMPED] 未读章数被钳到 0；[INVALID] 刷新目标卷不存在；[DEGRADED] 输入被降级处置。 */
enum class BadgeMark { PLAIN, CLAMPED, INVALID, DEGRADED }

/** 宿主四态：[Ready] 常规；[Degraded] 章数非法；[Empty] 零卷；[Failed] 数据缺失。 */
enum class BadgeStage { Ready, Degraded, Empty, Failed }
