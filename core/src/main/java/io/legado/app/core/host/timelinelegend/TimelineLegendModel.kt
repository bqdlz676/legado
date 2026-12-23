package io.legado.app.core.host.timelinelegend

/**
 * 时间轴图例（纪年 / 朝代带）纯数据模型。
 *
 * 本包解决的问题：把一整包纪年带从外部清单归一为「可确定绘制序 + 可见性 + 密度档」
 * 的纯 JVM 状态快照，供上层绢帛军图时间轴贴用；不持有任何 UI / 平台类型，独立声明
 * 自己的事件、标记与状态枚举，不引用其他 host 包（siblingFree）。
 */

/**
 * 一条纪年图例带。
 *
 * @property id 稳定标识，[LegendEvent.Toggle] 按它定位可见性。
 * @property label 带名；同 label 只保留首个（去重口径见 Host）。
 * @property startYear 起始年；null 表示年份缺失（仍绘制，整包进 Degraded）。
 * @property endYear 结束年；null 表示收束年未知。
 * @property tone 墨色档位索引，渲染层按它取色。
 */
data class LegendBand(
    val id: String,
    val label: String,
    val startYear: Int?,
    val endYear: Int?,
    val tone: Int,
)

/**
 * 图例当前快照（不可变，外部只读）。
 *
 * @property bands 已归一的带清单，按绘制序排列：startYear 升序、null 排末；重叠时后者压前者。
 * @property enabled 显式可见集合；空集表示全开（见判据②）。
 * @property density 密度档，合法域 1..3。
 */
data class LegendState(
    val bands: List<LegendBand>,
    val enabled: Set<String>,
    val density: Int,
)

/** 事件封闭集合：图例侧发动作，迁移规则收口在 [TimelineLegendHost]。 */
sealed interface LegendEvent {
    /** 数据就绪：整包带清单交给 Host 归一（去重 / 缺年份标记 / 排序）。 */
    data class DataReady(val bands: List<LegendBand>) : LegendEvent

    /** 数据源报缺 / 报错，携带原因。 */
    data class DataMissing(val reason: String) : LegendEvent

    /** 切换某条带的可见性；id 不存在记非法，不动作。 */
    data class Toggle(val id: String) : LegendEvent

    /** 设密度档；越界钳到 1..3 并计 clamped。 */
    data class SetDensity(val density: Int) : LegendEvent

    /** 复位到未装载态。 */
    data object Reset : LegendEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 非法输入 / 去重丢弃。 */
enum class LegendMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 越界被钳在合法域内（密度档）。 */
    CLAMPED,

    /** 非法输入或空态动作，状态不变。 */
    INVALID,

    /** 同 label 重复带被去重丢弃。 */
    DEDUPED,
}

/** 宿主四态：Ready / Degraded（存在缺年份带）/ Empty（零带未装载）/ Failed（携带 reason）。 */
enum class LegendStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
