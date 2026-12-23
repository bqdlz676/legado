package io.legado.app.core.host.readingbartizan

/**
 * 阅读角楼纯数据模型（为什么这样做：把楼体悬挑与望孔数折算成瞭望视野与是否孤悬的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 角楼规格（不可变，外部只读）。
 *
 * @property corbelProjectionDp 楼体悬挑（dp），钳到 [100, 700]（判据①）。
 * @property embrasureCount 望孔数，钳到 [0, 8]（判据②）。
 */
data class BartizanSpec(
    val corbelProjectionDp: Float,
    val embrasureCount: Int,
)

/**
 * 角楼状态快照（不可变，外部只读）。
 *
 * @property spec 当前角楼规格；未设悬挑时悬挑恒 0、望孔 0（判据⑥ Empty 口径）。
 * @property lookout 瞭望视野，按判据③折算并钳到 [0, 1]。
 * @property precarious 悬挑 > 600 且望孔 < 2 判为孤悬（判据④）。
 */
data class BartizanState(
    val spec: BartizanSpec,
    val lookout: Float,
    val precarious: Boolean,
)

/** 事件封闭集合：阅读角楼发动作，悬挑 / 望孔规则收口在 [ReadingbartizanHost]。 */
sealed interface ReadingbartizanEvent {

    /** 设楼体悬挑；越界钳到 [100, 700]，连续同悬挑同望孔幂等（判据①⑤）。 */
    data class SetProjection(val p: Float) : ReadingbartizanEvent

    /** 设望孔数；越界钳到 [0, 8]，连续同望孔同悬挑幂等（判据②⑤）。 */
    data class SetEmbrasures(val n: Int) : ReadingbartizanEvent

    /** 复位到未设悬挑态；累计统计不清零。 */
    data object Reset : ReadingbartizanEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 孤悬 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ReadingbartizanMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 悬挑或望孔越界被钳回。 */
    CLAMPED,

    /** 悬挑过大且望孔不足，判孤悬。 */
    PRECARIOUS,

    /** 连续同悬挑同望孔，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / precarious）/ Empty（未设悬挑）/ Failed。 */
enum class ReadingbartizanStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
