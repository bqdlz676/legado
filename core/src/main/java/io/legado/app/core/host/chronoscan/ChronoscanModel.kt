package io.legado.app.core.host.chronoscan

/**
 * 事件扫描状态机模型。纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明自己的
 * 标记与状态枚举，不引用其他 host 包（siblingFree）。
 *
 * 排布口径：带整数年的事件按年份升序；缺年份（year == null）排末尾并标 Unknown；
 * 同年事件保持来源序（稳定排序）。年份一律整数年，不引 java.time。
 */

/**
 * 一条待扫描的时间事件。
 *
 * @property id 事件唯一标识；完全同 id 只保留首条。
 * @property label 事件标题；空标签视为非法，被拒收。
 * @property year 整数年；null 表示年份缺失，落末尾 Unknown 段。
 */
data class ScanEvent(
    val id: String,
    val label: String,
    val year: Int?,
)

/**
 * 排布后的一条快照条目。
 *
 * @property event 原始事件（未改写字段）。
 * @property sourceIndex 在输入列表中的原始下标，用于追溯同年来源序。
 * @property yearLabel 年份文案：已知年为纪年文案，缺年为 [LABEL_UNKNOWN]。
 * @property unknown 年份是否缺失。
 */
data class ScanEntry(
    val event: ScanEvent,
    val sourceIndex: Int,
    val yearLabel: String,
    val unknown: Boolean,
)

/**
 * 扫描结果快照（不可变，外部只读）。
 *
 * @property entries 已排布条目：已知年升序在前，缺年在后。
 * @property knownCount 有年份的条目数。
 * @property unknownCount 缺年份的条目数。
 */
data class ScanState(
    val entries: List<ScanEntry>,
    val knownCount: Int,
    val unknownCount: Int,
)

/** 事件封闭集合：扫描侧发动作，迁移规则收口在 [ChronoscanHost]。 */
sealed interface ChronoscanEvent {

    /** 全量事件就绪（先去重、再拒收非法项，最后排布）。 */
    data class DataReady(val list: List<ScanEvent>) : ChronoscanEvent

    /** 事件源缺失 / 无法装载，落 Failed。 */
    data class DataMissing(val reason: String) : ChronoscanEvent

    /** 复位：清空事件与统计，回 Empty。 */
    data object Reset : ChronoscanEvent
}

/** 本包内收口标记。[PLAIN] 常规；[INVALID] 事件源缺失或空输入被拒；[DEGRADED] 有去重或拒收。 */
enum class ScanMark {
    PLAIN,
    INVALID,
    DEGRADED,
}

/**
 * 宿主四态：[Ready] 常规；[Degraded] 有去重 / 拒收；[Empty] 零有效事件；
 * [Failed] 事件源缺失，携带可读原因。
 */
enum class ScanStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
