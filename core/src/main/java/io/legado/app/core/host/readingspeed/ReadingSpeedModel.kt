package io.legado.app.core.host.readingspeed

/**
 * 阅读速度状态机模型（包 B）。
 *
 * 解决什么：按滑动窗口统计最近阅读速率（字 / 分钟），样本由事件携带时间戳，
 * 本件不读系统时钟，纯 JVM 纯数据，可离线单测。
 *
 * 口径（对齐派单判据）：
 * - 只统计窗口内（nowMs - atMs ≤ windowMs）的样本，窗口外剔除计 pruned（判据①）；
 * - chars ≤ 0 的样本丢弃计 dropped（判据②）；
 * - lastCpm = 窗口内总字数 × 60_000 / 实际跨度 ms，跨度为 0 取 0 计 zeroSpan（判据③）；
 * - 时间回退样本（atMs 小于上一笔）被拒计 rejected（判据④）；
 * - 样本数超 [MAX_SAMPLES] 条时丢最旧计 trimmed（判据⑤）；
 * - 宿主四态 Ready / Degraded / Empty / Failed（判据⑥）。
 */

/**
 * 单条阅读样本。
 *
 * @property atMs 样本时间戳（epoch 毫秒，由事件携带，Host 不取系统时钟）。
 * @property chars 该段读到的字数；≤0 会被 Host 丢弃。
 */
data class SpeedSample(
    val atMs: Long,
    val chars: Int,
)

/**
 * 速度状态快照（不可变，外部只读）。
 *
 * @property samples 窗口内保留的样本（按到达顺序）。
 * @property windowMs 当前滑动窗口长度（毫秒）。
 * @property lastCpm 最近一次算出的速率（字 / 分钟）；无样本或跨度为 0 时为 0。
 */
data class SpeedState(
    val samples: List<SpeedSample>,
    val windowMs: Long,
    val lastCpm: Int,
) {

    companion object {
        /** 空快照：无样本、默认窗口、速率 0。 */
        val Empty: SpeedState = SpeedState(
            samples = emptyList(),
            windowMs = DEFAULT_WINDOW_MS,
            lastCpm = 0,
        )
    }
}

/** 速度事件封闭集合：迁移规则收口在 [ReadingSpeedHost]。 */
sealed interface ReadingSpeedEvent {

    /** 上报一条阅读样本。 */
    data class Sample(val atMs: Long, val chars: Int) : ReadingSpeedEvent

    /** 调整滑动窗口长度（毫秒）；非正值被拒。 */
    data class SetWindow(val ms: Long) : ReadingSpeedEvent

    /** 清空样本与速率，窗口复位；累计统计不清零。 */
    data object Reset : ReadingSpeedEvent

    /** 以给定时间戳为基准重算窗口并刷新速率，不新增样本。 */
    data class ComputeNow(val atMs: Long) : ReadingSpeedEvent
}

/** 最近一次事件的处置标记，供观测打点与单测断言。 */
enum class ReadingSpeedMark {
    PLAIN,
    REJECTED,
    PRUNED,
    DROPPED,
    ZERO_SPAN,
    TRIMMED,
}

/** 宿主显式状态：[Ready] 正常；[Degraded] 有剔除 / 丢弃 / 零跨度 / 裁剪；[Empty] 无样本；[Failed] 失败预留。 */
enum class ReadingSpeedStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}

/** 默认窗口长度：60 秒 = 60_000 毫秒。 */
const val DEFAULT_WINDOW_MS: Long = 60_000L

/** 样本保留上限：超出后丢最旧。 */
const val MAX_SAMPLES: Int = 240

/** 字 / 分钟换算系数：一分钟的毫秒数。 */
const val CPM_FACTOR: Long = 60_000L
