package io.legado.app.core.host.astroband

/**
 * 节气分段状态机模型。纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明自己的
 * 标记与状态枚举，不引用其他 host 包（siblingFree）。
 *
 * 口径：一年按 365 天整数计，二十四节气等距切分；段内进度为 0..100 整数（向下取整），
 * 越界日序先夹紧再落段。全部序号为整数，不引天文库、不引 java.time。
 */

/**
 * 待分段的一年中的某一天。
 *
 * @property dayOfYear 年内日序 1..365；越界在宿主侧夹紧。
 */
data class DayPoint(
    val dayOfYear: Int,
)

/**
 * 一个节气区间条目。
 *
 * @property index 节气序 0..23（立春起）。
 * @property name 节气名。
 * @property startDay 区间首日（含）。
 * @property endDay 区间末日（含）。
 */
data class Term(
    val index: Int,
    val name: String,
    val startDay: Int,
    val endDay: Int,
)

/**
 * 分段后的一条快照条目。
 *
 * @property source 原始日序（未改写字段）。
 * @property day 夹紧后的日序。
 * @property termIndex 所属节气序。
 * @property termName 节气名。
 * @property progress 本段进度 0..100 整数。
 * @property clamped 原始日序是否发生过夹紧。
 */
data class BandEntry(
    val source: DayPoint,
    val day: Int,
    val termIndex: Int,
    val termName: String,
    val progress: Int,
    val clamped: Boolean,
)

/**
 * 分段结果快照（不可变，外部只读）。
 *
 * @property entries 已分段条目。
 * @property locatedCount 成功落段的条目数。
 * @property clampedCount 发生过日序夹紧的条目数。
 */
data class BandState(
    val entries: List<BandEntry>,
    val locatedCount: Int,
    val clampedCount: Int,
)

/** 事件封闭集合：分段侧发动作，迁移规则收口在 [AstrobandHost]。 */
sealed interface AstrobandEvent {

    /** 全量日序就绪（逐条夹紧、落段，最后汇总）。 */
    data class DataReady(val days: List<Int>) : AstrobandEvent

    /** 节气表缺失 / 无法装载，落 Failed。 */
    data class DataMissing(val reason: String) : AstrobandEvent

    /** 复位：清空条目与统计，回 Empty。 */
    data object Reset : AstrobandEvent
}

/** 本包内收口标记。[PLAIN] 常规；[INVALID] 源缺失；[DEGRADED] 有夹紧。 */
enum class BandMark {
    PLAIN,
    INVALID,
    DEGRADED,
}

/**
 * 宿主四态：[Ready] 常规；[Degraded] 有日序夹紧；[Empty] 零有效日序；
 * [Failed] 节气表缺失，携带可读原因。
 */
enum class BandStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
