package io.legado.app.core.host.timeread

/**
 * 单章阅读时长估算模型（纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明
 * 自己的规则、结论、档位与处置标记，不引用其他 host 包）。
 *
 * 口径：按章字数与当前速度档（字 / 分钟，整数）折算读完秒数；除法取整，余数单独
 * 折算成秒。时间戳 nowMs 一律由调用方注入，本包不读系统钟。
 */

/**
 * 待估算章节（输入契约）。
 *
 * @property chapterIndex 章下标。
 * @property wordCount 本章字数；负值在 Host 侧判 Failed。
 */
data class ReadRule(val chapterIndex: Int, val wordCount: Int)

/**
 * 单章估算结论（不可变，外部只读）。
 *
 * @property chapterIndex 章下标。
 * @property wordCount 本章字数。
 * @property seconds 预计读完秒数；零字章恒为 0。
 * @property speedWordsPerMin 折算所用速度（字 / 分钟）。
 * @property band 速度档位：慢读 / 稳读 / 快读。
 */
data class ReadEntry(
    val chapterIndex: Int,
    val wordCount: Int,
    val seconds: Int,
    val speedWordsPerMin: Int,
    val band: SpeedBand,
)

/** 速度档位：按字 / 分钟划分，仅作展示与分组，不参与时长折算。 */
enum class SpeedBand {
    SLOW,
    STEADY,
    SWIFT,
}

/**
 * 估算只读快照。
 *
 * @property entries 各章结论，顺序为输入原序。
 * @property totalSeconds 各章预计读完秒数之和。
 * @property speedWordsPerMin 本次折算速度（字 / 分钟）。
 * @property nowMs 注入的当前时间戳；不读系统钟。
 * @property reason 拦截或降级原因；正常通过为空串。
 */
data class ReadState(
    val entries: List<ReadEntry>,
    val totalSeconds: Int,
    val speedWordsPerMin: Int,
    val nowMs: Long,
    val reason: String,
)

/** 处置标记：PLAIN 直出；COARSE 速度过低、估算偏粗；INVALID 输入非法。 */
enum class ReadMark {
    PLAIN,
    COARSE,
    INVALID,
}

/** 估算状态机输入事件封闭集合。 */
sealed interface ReadEvent {

    /** 批量估算一组章节；speedWordsPerMin 为当前速度（字 / 分钟）。 */
    data class Estimate(val rules: List<ReadRule>, val speedWordsPerMin: Int, val nowMs: Long) : ReadEvent

    /** 复位：回到无估算初始态；累计统计不清零。 */
    data object Reset : ReadEvent
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class ReadStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}

/** 速度下限（字 / 分钟）；低于此值按非法处理。 */
const val MIN_SPEED: Int = 1

/** 慢读上界：速度不超过此值记 SLOW 档。 */
const val SLOW_BAND_MAX: Int = 99

/** 稳读上界：速度不超过此值记 STEADY 档；超过记 SWIFT 档。 */
const val STEADY_BAND_MAX: Int = 249

/** 粗估阈值：速度不超过此值时估算偏粗，落 Degraded。 */
const val COARSE_SPEED: Int = 29
