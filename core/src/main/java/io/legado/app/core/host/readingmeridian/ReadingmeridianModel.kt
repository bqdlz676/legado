package io.legado.app.core.host.readingmeridian

/**
 * 阅读子午纯数据模型（为什么这样做：把一天中的小时段与折算出的节律档位 / 推荐强度收口成
 * 不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 子午规格（不可变，外部只读）。
 *
 * @property hour 一天中的小时；越界先取模回绕到 [0, 24)，计 wrapped（判据①）。
 */
data class MeridianSpec(
    val hour: Int,
)

/**
 * 子午状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property band 节律档位：晨 / 昼 / 夕 / 夜；未命中回落 "夜" 计 invalid（判据②）。
 * @property intensity 该时段推荐强度：晨 0.8 / 昼 0.6 / 夕 0.7 / 夜 0.35（判据③）。
 */
data class MeridianState(
    val spec: MeridianSpec,
    val band: String,
    val intensity: Float,
)

/** 事件封闭集合：阅读侧发动作，小时归一与档位折算规则收口在 [ReadingmeridianHost]。 */
sealed interface ReadingmeridianEvent {

    /** 设阅读小时；越界取模回绕计 wrapped，档位回落计 invalid（判据①②）。 */
    data class SetHour(val h: Int) : ReadingmeridianEvent

    /** 复位到未设小时态；累计统计不清零。 */
    data object Reset : ReadingmeridianEvent
}

/** 本包内收口标记：常规接受 / 跨日回绕 / 档位回落 / 重复幂等 / 被拒。 */
enum class ReadingmeridianMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 小时越界，按 24 小时制取模回绕。 */
    WRAPPED,

    /** 小时未命中四段档位，回落 "夜"。 */
    INVALID,

    /** 同一小时重复下发，状态未变，幂等不改状态。 */
    IDEMPOTENT,

    /** Failed 下被挡回的动作。 */
    REJECTED,
}

/** 宿主四态：Ready / Degraded（有 wrapped / invalid）/ Empty（未设小时）/ Failed。 */
enum class ReadingmeridianStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
