package io.legado.app.core.host.tocshut

/**
 * 目录两级折叠模型（卷 / 章）。纯 JVM 纯数据：不持有 UI、平台类型或时间器，
 * 本包独立声明自己的节点、行、状态与事件，不引用其他 host 包。
 */

/** 行类型：[VOLUME] 卷行；[CHAPTER] 章行。 */
enum class ShutKind { VOLUME, CHAPTER }

/** 章节点。 */
data class ChapterNode(val id: String, val title: String)

/** 卷节点：title 卷名，chapters 卷内章序列。 */
data class VolumeNode(val title: String, val chapters: List<ChapterNode>)

/**
 * 可见行快照（不可变，外部只读）。
 *
 * @property rowId 行标识；卷行为卷序号串，章行为章 id。
 * @property kind 行类型。
 * @property title 行标题。
 * @property indent 缩进层级：卷行 0，展开卷下的章行 1。
 * @property volumeIndex 所属卷序号；卷行即自身序号。
 * @property chapterOffset 卷内章序号；卷行为 -1。
 */
data class ShutRow(
    val rowId: String,
    val kind: ShutKind,
    val title: String,
    val indent: Int,
    val volumeIndex: Int,
    val chapterOffset: Int,
)

/** 折叠视图状态快照。 */
data class ShutState(
    val rows: List<ShutRow>,
    val expandedVolumes: Set<Int>,
    val currentRowId: String,
    val volumeCount: Int,
    val chapterCount: Int,
)

/** 事件封闭集合：视觉侧发动作，迁移规则收口在 [TocShutHost]。 */
sealed interface ShutEvent {
    /** 事件时刻：调用方传入，本包不读系统钟；各子类同名成员覆写本声明。 */
    val nowMs: Long

    /** 装载整棵目录树；nowMs 为调用方传入的事件时刻，本包不读系统钟。 */
    data class SetTree(val volumes: List<VolumeNode>, override val nowMs: Long = 0L) : ShutEvent

    /** 展开指定卷。 */
    data class ExpandVolume(val volumeIndex: Int, override val nowMs: Long = 0L) : ShutEvent

    /** 收起指定卷。 */
    data class CollapseVolume(val volumeIndex: Int, override val nowMs: Long = 0L) : ShutEvent

    /** 按全量章下标定位章节：自动展开所在卷并记当前行。 */
    data class LocateChapter(val chapterIndex: Int, override val nowMs: Long = 0L) : ShutEvent

    /** 目录数据缺失 / 无法装载，落 Failed。 */
    data class DataMissing(val reason: String, override val nowMs: Long = 0L) : ShutEvent
}

/** 本包内收口标记。[PLAIN] 常规；[CLAMPED] 下标被钳制；[INVALID] 目标不存在；[DEGRADED] 数据被降级处置。 */
enum class ShutMark { PLAIN, CLAMPED, INVALID, DEGRADED }

/** 宿主四态：[Ready] 常规；[Degraded] 章 id 重复；[Empty] 零卷；[Failed] 数据缺失。 */
enum class ShutStage { Ready, Degraded, Empty, Failed }
