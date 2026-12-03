package io.legado.app.ui.video

/**
 * WB255 · 视频进度条拖拽吸附状态机（ui/video 层纯 JVM 状态定义）。
 *
 * 职责边界：本件只管「拖拽目标时刻 × 候选关键时间戳表 × 吸附容差 → 吸附最近候选 /
 * 容差外原位定位 / 吸附后越界夹取 / 非法输入拒绝」的快照与事件；不接播放器实例、
 * 不取平台时钟、不发起实际 seek（播放控制归 VideoPlayerActivity 与接线层），字幕
 * 排版与描边归 Subtitle* 件，倍速档位归 PlaybackSpeedLadder，悬浮窗几何归
 * PipPositionMachine，彼此不重叠。
 *
 * 纯 Kotlin：不 import android.* / androidx.* / io.legado.app.ui.book.*，可在普通
 * JVM 单测内直接构造与断言；同包类型按名引用，不跨包依赖。
 */

/**
 * 拖拽吸附集中阈值表；规格切片与既有视频件均无「进度条拖拽吸附毫秒容差」条文，下列
 * 数值为兜底档位（理由见各项 KDoc），B 段可用真机样本复核后回改本表。
 */
object SeekSnapPolicy {

    /**
     * 默认吸附容差（毫秒）：目标时刻与候选关键时间戳之差 ≤ 本值即吸附到该候选。
     *
     * 兜底取值理由（W21）：既有件中 `ui/main/SeekDragState.kt:161` 的
     * `SNAP_TOLERANCE = 0.02` 是阅读进度章首章尾的比例容差（无量纲、非毫秒），
     * 不能直接换算到视频时间轴；视频规格切片无拖拽吸附条文。触屏进度条拖动吸附手感
     * 常用 0.8–1.2 秒一档，取 1000ms：过小易在候选点附近抖动回跳，过大把邻近章节 /
     * 关键帧误吸到非目标刻度。调用方仍可在事件入参处显式传容差，本常量仅作缺省档。
     */
    const val DEFAULT_SNAP_TOLERANCE_MS: Double = 1_000.0

    /** 兜底口径备注：规格无视频进度条拖拽吸附条文，容差为派单规则下的兜底档位，B 段按真机样本复核。 */
    @Suppress("unused")
    const val POLICY_FALLBACK_NOTE: String =
        "兜底档位：规格无视频拖拽吸附容差条文，毫秒容差按触屏常用手感档取定"
}

/**
 * 吸附候选越界后的夹取方向：吸附命中的候选时刻落在时轴 [0, durationMs] 之外时，
 * 先夹回时轴内并回报方向，禁静默夹取。
 */
enum class SeekSnapClampReason {

    /** 未越界：吸附候选即落在时轴内。 */
    NONE,

    /** 候选小于 0：夹到下界 0。 */
    BELOW_ZERO,

    /** 候选大于媒体时长：夹到上界总时长。 */
    ABOVE_DURATION,
}

/**
 * 夹取回报：越界候选原值、夹取后时刻与方向；未越界方向为 [SeekSnapClampReason.NONE]。
 * 夹取不许静默：每条收敛分支都落到本回报的一个取值，供宿主落日志与回退展示。
 *
 * @property originalMs 夹取前命中的候选时刻（越界值原样留痕）
 * @property clampedMs 夹取后时刻，落在 [0, durationMs] 内
 * @property reason 夹取方向码
 */
data class SeekSnapClampReport(
    val originalMs: Double,
    val clampedMs: Double,
    val reason: SeekSnapClampReason,
)

/**
 * 拒绝原因封闭集合；每条边界分支显式登记原因码与可读细节，不用 null / 默认值兜底。
 *
 * 被拒绝的拖拽请求不产生可落地的吸附 / 定位结果；拒绝前状态由归约器原样保留。
 */
sealed class SeekSnapRejectReason {

    /** 时轴长度非正（≤ 0 或 NaN / ±Inf）：没有可定位的时间轴。 */
    data class NonPositiveDuration(val detail: String) : SeekSnapRejectReason()

    /** 吸附容差非正（≤ 0 或 NaN / ±Inf）：吸附窗口几何上不成立，除零 / 零宽保护前置拒绝。 */
    data class NonPositiveTolerance(val detail: String) : SeekSnapRejectReason()

    /** 目标时刻越界：小于 0 或大于媒体时长（含非有限值），无法在时轴内裁决。 */
    data class TargetOutOfRange(val detail: String) : SeekSnapRejectReason()

    /** 候选关键时间戳表为空：没有可吸附的刻度，禁止静默退化为原位定位。 */
    data class EmptyCandidates(val detail: String) : SeekSnapRejectReason()

    /** 候选表内含非有限值（NaN / ±Inf）：距离比较无定义，整条请求显式拒绝。 */
    data class CandidateNotFinite(val detail: String) : SeekSnapRejectReason()
}

/**
 * 拖拽吸附快照（sealed 五态）。
 *
 * 态族：无在拖 [Idle] → 原位定位 [Located]（容差内无候选）/ 吸附 [Snapped]
 * （最近候选在容差内）/ 越界夹取 [Clamped]（吸附候选落在时轴外，已夹回并留痕）；
 * 非法输入落 [Rejected] 并携带原因码。
 */
sealed class SeekSnapState {

    /** 无在拖：初始态 / 拖拽取消后；不携带任何位置字段。 */
    object Idle : SeekSnapState()

    /**
     * 已定位：目标时刻落在时轴内，但距所有候选均超出吸附容差，不吸附，原位返回目标时刻。
     *
     * @property targetTimeMs 拖拽目标时刻（毫秒，落在 [0, durationMs] 内，原样留痕）
     */
    data class Located(val targetTimeMs: Double) : SeekSnapState()

    /**
     * 已吸附：最近候选在容差内，松手吸附到该候选；候选落在时轴内，未发生越界夹取。
     *
     * @property targetTimeMs 拖拽目标时刻（毫秒，吸附前原值留痕）
     * @property candidateTimeMs 命中候选时刻（毫秒）
     * @property candidateIndex 命中候选在入参表中的下标（0-based，确定序留痕）
     * @property distanceMs 目标到命中候选的绝对距离（毫秒，≤ 容差）
     */
    data class Snapped(
        val targetTimeMs: Double,
        val candidateTimeMs: Double,
        val candidateIndex: Int,
        val distanceMs: Double,
    ) : SeekSnapState()

    /**
     * 已夹取：吸附命中的候选落在时轴 [0, durationMs] 之外，夹回时轴内；原值与夹取值
     * 同时留痕，夹取禁静默。
     *
     * @property targetTimeMs 拖拽目标时刻（毫秒，吸附前原值留痕）
     * @property clamp 越界候选的夹取回报（原值 / 夹取值 / 方向）
     */
    data class Clamped(
        val targetTimeMs: Double,
        val clamp: SeekSnapClampReport,
    ) : SeekSnapState()

    /**
     * 拒绝：请求未通过校验，未产生可落地的吸附 / 定位结果。
     *
     * @property reason 拒绝原因码（含可读细节）
     */
    data class Rejected(val reason: SeekSnapRejectReason) : SeekSnapState()
}

/**
 * 拖拽吸附事件封闭集合；接线层只把进度条拖拽回调翻译成这里的对象，
 * 迁移与吸附规则全部归 [SeekSnapResolver]。
 */
sealed interface SeekSnapEvent {

    /**
     * 拖拽吸附请求：按时轴长度、目标时刻、吸附容差与候选关键时间戳表裁决吸附 / 定位 / 夹取。
     *
     * @param durationMs 媒体总时长（毫秒，须为有限正数）
     * @param targetTimeMs 拖拽松手时刻（毫秒，须落在 [0, durationMs] 内）
     * @param toleranceMs 吸附容差（毫秒，须为有限正数；距离 ≤ 本值才算吸附）
     * @param candidates 候选关键时间戳表（毫秒，非空；元素须为有限值，顺序由归约器按确定序裁决）
     */
    data class SeekRequest(
        val durationMs: Double,
        val targetTimeMs: Double,
        val toleranceMs: Double,
        val candidates: List<Double>,
    ) : SeekSnapEvent

    /** 拖拽取消 / 移出进度条：回到无在拖态，不产生定位结果。 */
    object Cancel : SeekSnapEvent
}
