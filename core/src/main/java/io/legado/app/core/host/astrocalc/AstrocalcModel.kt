package io.legado.app.core.host.astrocalc

/**
 * 干支纪年换算状态机模型。纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明自己的
 * 标记与状态枚举，不引用其他 host 包（siblingFree）。
 *
 * 口径：公历年 / 月序 / 日序均为整数；立春（按 2 月 4 日近似）前的正月仍属上一年，
 * 月支归丑；月干按五虎遁由年干起寅月顺推。不引天文库、不引 java.time。
 */

/**
 * 待换算的一个公历日期。
 *
 * @property year 公历年（整数，可负）。
 * @property month 月序 1..12；越界拒收。
 * @property day 日序 1..31；越界拒收。
 */
data class CalcSource(
    val year: Int,
    val month: Int,
    val day: Int,
)

/**
 * 一组干支。
 *
 * @property stem 天干单字。
 * @property branch 地支单字。
 * @property combined 干支合文（天干 + 地支）。
 */
data class GanZhi(
    val stem: String,
    val branch: String,
    val combined: String,
)

/**
 * 换算后的一条快照条目。
 *
 * @property source 原始日期（未改写字段）。
 * @property adjustedYear 立春修正后用于纪年的年。
 * @property yearGanzhi 年干支。
 * @property monthGanzhi 月干支。
 * @property corrected 是否发生过立春归属修正。
 */
data class CalcEntry(
    val source: CalcSource,
    val adjustedYear: Int,
    val yearGanzhi: GanZhi,
    val monthGanzhi: GanZhi,
    val corrected: Boolean,
)

/**
 * 换算结果快照（不可变，外部只读）。
 *
 * @property entries 已换算条目（被拒收者不在其内）。
 * @property validCount 有效条目数。
 * @property correctedCount 发生过立春修正的条目数。
 */
data class CalcState(
    val entries: List<CalcEntry>,
    val validCount: Int,
    val correctedCount: Int,
)

/** 事件封闭集合：换算侧发动作，迁移规则收口在 [AstrocalcHost]。 */
sealed interface AstrocalcEvent {

    /** 全量日期就绪（先拒收非法，再逐条换算）。 */
    data class DataReady(val items: List<CalcSource>) : AstrocalcEvent

    /** 历法表缺失 / 无法装载，落 Failed。 */
    data class DataMissing(val reason: String) : AstrocalcEvent

    /** 复位：清空条目与状态，累计统计保留，回 Empty。 */
    data object Reset : AstrocalcEvent
}

/** 本包内收口标记。[PLAIN] 常规；[INVALID] 源缺失；[DEGRADED] 有拒收或修正。 */
enum class CalcMark {
    PLAIN,
    INVALID,
    DEGRADED,
}

/**
 * 宿主四态：[Ready] 无拒收（立春修正与否不影响 Ready）；[Degraded] 有拒收；[Empty] 零有效日期；
 * [Failed] 历法表缺失，携带可读原因。
 */
enum class CalcStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
