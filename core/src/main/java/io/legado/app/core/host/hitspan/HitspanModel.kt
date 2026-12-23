package io.legado.app.core.host.hitspan

/**
 * 全文搜索命中区间计算模型。纯 JVM 纯数据，不持有任何 UI / 平台类型；
 * 本包自声明区间载体、事件与四态枚举，不引用其余搜索包。
 *
 * 口径：偏移按字符计，区间为半开 [start, end)；匹配大小写不敏感，仅对 ASCII
 * 字母做折叠（A-Z 归并到 a-z），非 ASCII 字符按原码逐字比较；全程不用正则。
 */

/** 单条命中区间：[start, end)，start 为命中首字符偏移，end 为命中尾字符偏移。 */
data class HitSpan(
    val start: Int,
    val end: Int,
)

/**
 * 扫描快照（不可变，外部只读）。
 *
 * @property keyword 本次扫描关键词（原文，未折叠）
 * @property spans 实际保留的命中区间清单（已按上限钳位）
 * @property totalMatches 钳位前正文内命中总数（含被裁掉的部分）
 * @property keptCount 实际保留条数
 * @property truncated 命中总数是否超过上限而被截断
 * @property limit 本包命中条数上限
 * @property nowMs 扫描回执时刻入参；本包不读系统钟，只原样留痕
 */
data class SpanSnapshot(
    val keyword: String,
    val spans: List<HitSpan>,
    val totalMatches: Int,
    val keptCount: Int,
    val truncated: Boolean,
    val limit: Int,
    val nowMs: Long,
)

/** 扫描链封闭事件集合：视觉层发动作，收口规则落在 [HitspanHost]。 */
sealed interface SpanEvent {

    /** 对 [text] 扫描 [keyword]；[nowMs] 为入参时刻。 */
    data class Scan(
        val text: String,
        val keyword: String,
        val nowMs: Long,
    ) : SpanEvent

    /** 清空扫描结果，回到初始空态；累计统计不清零。 */
    data object Reset : SpanEvent
}

/** 事件回执标记：OK 规则通过；INVALID 被规则拦截，状态按四态落位。 */
enum class SpanMark {

    OK,
    INVALID,
}

/**
 * 宿主显式四态：
 * [Ready] 有命中且未被钳位；[Degraded] 有命中但超出上限被截断；
 * [Empty] 空正文 / 空关键词 / 零命中；[Failed] 非法入参（关键词长于正文）。
 */
sealed interface SpanHostState {

    /** 命中齐备，清单未截断。 */
    data class Ready(
        val snapshot: SpanSnapshot,
    ) : SpanHostState

    /** 命中超出上限，仅保留前 [SpanSnapshot.limit] 条。 */
    data class Degraded(
        val snapshot: SpanSnapshot,
    ) : SpanHostState

    /** 无可扫描内容或零命中。 */
    data class Empty(
        val snapshot: SpanSnapshot,
    ) : SpanHostState

    /** 非法入参：携带可读原因码，等待下一次合法扫描恢复。 */
    data class Failed(
        val reasonCode: String,
        val snapshot: SpanSnapshot,
    ) : SpanHostState
}

/** 宿主显式状态枚举，供视觉层按态分流；与 [SpanHostState] 一一对应。 */
enum class SpanStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}
