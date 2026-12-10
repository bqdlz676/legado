package io.legado.app.core.host.tochit

/**
 * 目录点击反查模型。纯 JVM 纯数据：行下标 → 章节号与卷内偏移，
 * 不触碰 UI、平台类型与系统钟；本包独立声明条目、状态与事件。
 */

/**
 * 目录条目（一行）。
 *
 * @property chapterId 章节唯一标识。
 * @property chapterNo 章节号（全量序号，从 1 起记；非法装载为 -1）。
 * @property volumeIndex 所属卷序号。
 * @property offsetInVolume 卷内章偏移（从 0 起）。
 */
data class TocHitEntry(
    val chapterId: String,
    val chapterNo: Int,
    val volumeIndex: Int,
    val offsetInVolume: Int,
)

/** 反查结果快照。 */
data class HitState(
    val rows: List<TocHitEntry>,
    val hitRowIndex: Int,
    val hit: TocHitEntry,
)

/** 事件封闭集合：迁移规则收口在 [TocHitHost]。 */
sealed interface HitEvent {
    /** 事件时刻戳；各子事件统一携带，便于宿主累计 lastEventMs。 */
    val nowMs: Long

    /** 装载目录条目序列；nowMs 为调用方传入的事件时刻。 */
    data class SetEntries(val entries: List<TocHitEntry>, override val nowMs: Long = 0L) : HitEvent

    /** 按可见行下标点选反查。 */
    data class Pick(val rowIndex: Int, override val nowMs: Long = 0L) : HitEvent

    /** 目录数据缺失 / 无法装载，落 Failed。 */
    data class DataMissing(val reason: String, override val nowMs: Long = 0L) : HitEvent
}

/** 本包内收口标记。[PLAIN] 常规；[CLAMPED] 下标被钳制；[INVALID] 行下标越界；[DEGRADED] 数据被降级处置。 */
enum class HitMark { PLAIN, CLAMPED, INVALID, DEGRADED }

/** 宿主四态：[Ready] 常规；[Degraded] 章 id 重复；[Empty] 零条目；[Failed] 数据缺失。 */
enum class HitStage { Ready, Degraded, Empty, Failed }
