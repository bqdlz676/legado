package io.legado.app.core.host.chronomark

/**
 * 纪元标注状态机模型。纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明自己的
 * 标记与状态枚举，不引用其他 host 包（siblingFree）。
 *
 * 换算口径：按朝代 / 节目段把整数年换算成纪年文案；落在两段交界（一段末年、另一段
 * 元年）的年份标双纪年；段外年份回退公元直记。年份一律整数年，不引 java.time。
 */

/**
 * 一个朝代 / 年号段。
 *
 * @property name 段名（朝代或年号标识），用于去重与追溯。
 * @property startYear 段起整数年（含）。
 * @property endYear 段止整数年（含）；必须 >= [startYear]。
 * @property eraName 年号文案，如「贞观」。
 * @property eraStartYear 该年号元年对应的公历整数年。
 */
data class EraSegment(
    val name: String,
    val startYear: Int,
    val endYear: Int,
    val eraName: String,
    val eraStartYear: Int,
)

/**
 * 一条纪年标注结果。
 *
 * @property year 被换算的整数年。
 * @property primary 主纪年文案。
 * @property secondary 副纪年文案；双纪年时非空，否则为 null。
 * @property dual 是否跨界双纪年。
 */
data class MarkEntry(
    val year: Int,
    val primary: String,
    val secondary: String?,
    val dual: Boolean,
)

/**
 * 标注结果快照（不可变，外部只读）。
 *
 * @property entries 标注条目，按输入年份顺序保留。
 * @property dualCount 双纪年条目数。
 * @property fallbackCount 落不到任何段、回退公元直记的条目数。
 */
data class MarkState(
    val entries: List<MarkEntry>,
    val dualCount: Int,
    val fallbackCount: Int,
)

/** 事件封闭集合：标注侧发动作，迁移规则收口在 [ChronomarkHost]。 */
sealed interface ChronomarkEvent {

    /** 登记朝代 / 年号段（先去重、再拒收非法段）。 */
    data class Register(val segments: List<EraSegment>) : ChronomarkEvent

    /** 对给定年份列表逐条换算纪年文案。 */
    data class Annotate(val years: List<Int>) : ChronomarkEvent

    /** 标注源缺失 / 无法装载，落 Failed。 */
    data class DataMissing(val reason: String) : ChronomarkEvent

    /** 复位：清空段、标注与统计，回 Empty。 */
    data object Reset : ChronomarkEvent
}

/** 本包内收口标记。[PLAIN] 常规；[INVALID] 源缺失；[DEGRADED] 有拒收 / 去重 / 回退。 */
enum class MarkMark {
    PLAIN,
    INVALID,
    DEGRADED,
}

/**
 * 宿主四态：[Ready] 常规；[Degraded] 有拒收、去重或段外回退；[Empty] 零标注；
 * [Failed] 源缺失，携带可读原因。
 */
enum class MarkStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
