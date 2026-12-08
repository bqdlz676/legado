package io.legado.app.core.host.prefetchcalc

/**
 * 预取收益估算模型（纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明
 * 自己的规则、结论、事件与处置标记，不引用其他 host 包）。
 *
 * 口径：按章字数与历史翻页速度（页 / 分钟）估算预取该章能节省的阅读等待毫秒，
 * 并按收益降序给出优先级；已缓存章收益记 0、优先级记 0。全部用整数运算，不读系统钟。
 */

/**
 * 单条待估算章节（输入契约）。
 *
 * @property chapterIndex 章下标。
 * @property wordCount 本章字数；负值在 Host 侧判 Failed。
 * @property alreadyCached 本章正文是否已在缓存；已缓存不再计收益。
 */
data class EstimateRule(val chapterIndex: Int, val wordCount: Int, val alreadyCached: Boolean)

/**
 * 单章收益结论（不可变，外部只读）。
 *
 * @property chapterIndex 章下标。
 * @property wordCount 本章字数。
 * @property savedMs 预计节省毫秒；已缓存章恒为 0。
 * @property priority 优先级：收益降序排名，从 1 起；已缓存章恒为 0。
 * @property cached 结论是否来自已缓存章。
 */
data class EstimateEntry(
    val chapterIndex: Int,
    val wordCount: Int,
    val savedMs: Int,
    val priority: Int,
    val cached: Boolean,
)

/**
 * 估算只读快照。
 *
 * @property entries 各章收益结论，顺序为输入原序。
 * @property totalSavedMs 各章预计节省毫秒之和。
 * @property speedPagesPerMin 历史翻页速度（页 / 分钟）。
 * @property nowMs 注入的当前时间戳；不读系统钟。
 * @property reason 拦截或降级原因；正常通过为空串。
 */
data class EstimateState(
    val entries: List<EstimateEntry>,
    val totalSavedMs: Int,
    val speedPagesPerMin: Int,
    val nowMs: Long,
    val reason: String,
)

/** 处置标记：PLAIN 直出；LOWSPEED 速度过慢、估算偏粗；INVALID 输入非法。 */
enum class EstimateMark {
    PLAIN,
    LOWSPEED,
    INVALID,
}

/** 估算状态机输入事件封闭集合。 */
sealed interface EstimateEvent {

    /** 批量估算一组章节；speedPagesPerMin 为历史翻页速度（页 / 分钟）。 */
    data class Estimate(val rules: List<EstimateRule>, val speedPagesPerMin: Int, val nowMs: Long) : EstimateEvent

    /** 复位：回到无估算初始态；累计统计不清零。 */
    data object Reset : EstimateEvent
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class EstimateStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}

/** 每页字数估算口径。 */
const val WORDS_PER_PAGE: Int = 300

/** 速度下限（页 / 分钟）；低于此值按非法处理。 */
const val MIN_SPEED: Int = 1

/** 低速阈值：速度不超过此值时估算偏粗，落 Degraded。 */
const val LOW_SPEED: Int = 4

/** 每分钟毫秒数：翻页等待毫秒 = 每分钟毫秒 / 每分钟页数。 */
const val MS_PER_MINUTE: Int = 60_000
