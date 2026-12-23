package io.legado.app.core.host.chronoband

/**
 * 时间轴分段状态机模型。纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明自己的
 * 标记与状态枚举，不引用其他 host 包（siblingFree）。
 *
 * 分段口径：给定起止整数年与画布屏宽，算出每一段刻度的横向位置与文案；标签过密时
 * 抽稀（保留部分刻度，其余记 kept = false）。年份一律整数年，不引 java.time。
 */

/**
 * 一段时间轴的几何输入。
 *
 * @property startYear 起始整数年（含）。
 * @property endYear 结束整数年（含）；必须 >= [startYear]。
 * @property widthPx 画布横向像素宽；必须 >= [MIN_WIDTH_PX]。
 */
data class BandRange(
    val startYear: Int,
    val endYear: Int,
    val widthPx: Int,
)

/**
 * 一条刻度。
 *
 * @property year 刻度对应整数年。
 * @property xPx 横向像素坐标，已夹紧在 0..[BandRange.widthPx]。
 * @property label 刻度文案；负年按公元前出。
 * @property kept 抽稀后是否保留显示；false 表示被抽掉、仅占位。
 */
data class BandTick(
    val year: Int,
    val xPx: Int,
    val label: String,
    val kept: Boolean,
)

/**
 * 分段结果快照（不可变，外部只读）。
 *
 * @property ticks 全部刻度（含被抽稀的占位刻度），按年份升序。
 * @property step 本次采用的纪年步长（年）。
 * @property keptCount 抽稀后保留的刻度数。
 * @property thinnedCount 被抽稀掉的刻度数。
 */
data class BandState(
    val ticks: List<BandTick>,
    val startYear: Int,
    val endYear: Int,
    val step: Int,
    val keptCount: Int,
    val thinnedCount: Int,
)

/** 事件封闭集合：分段侧发动作，迁移规则收口在 [ChronobandHost]。 */
sealed interface ChronobandEvent {

    /** 按几何输入重算整段刻度。 */
    data class Build(val range: BandRange) : ChronobandEvent

    /** 分段源缺失 / 无法装载，落 Failed。 */
    data class DataMissing(val reason: String) : ChronobandEvent

    /** 复位：清空刻度，回 Empty。 */
    data object Reset : ChronobandEvent
}

/** 本包内收口标记。[PLAIN] 常规；[INVALID] 几何非法或源缺失；[DEGRADED] 发生过抽稀。 */
enum class BandMark {
    PLAIN,
    INVALID,
    DEGRADED,
}

/**
 * 宿主四态：[Ready] 常规；[Degraded] 标签过密被抽稀；[Empty] 零刻度；
 * [Failed] 几何非法或源缺失，携带可读原因。
 */
enum class BandStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
