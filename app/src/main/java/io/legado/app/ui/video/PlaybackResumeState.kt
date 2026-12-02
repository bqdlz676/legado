package io.legado.app.ui.video

/**
 * 视频播放进度与续播恢复的纯状态集合（不接播放器实例、不碰 MediaPlayer / ExoPlayer 类型）。
 *
 * 〔为什么需要本文件〕接线层把播放器回调翻译成 [PlaybackResumeEvent]，迁移与落盘裁决全部收口在
 * [PlaybackResumeMachine]；本文件只登记状态语义、事件集合、错误原因码与节流阈值，视觉 / 播放控制
 * 层不得自行改状态。纯 Kotlin，无平台依赖。
 *
 * 〔边界〕本文件不持有播放器、不读时钟（时间由事件入参注入）、不做 IO；位置单位一律毫秒（Long）。
 */

/**
 * 进度保存与续播裁决的集中阈值表；规格切片未给视频进度条文，下列数值均为兜底档位（理由见各项 KDoc），
 * B 段可用真实播放样本复核后回改本表。
 */
object PlaybackResumePolicy {

    /** 两次落盘之间的最小间隔（毫秒）；间隔内的进度回调不再触发保存。 */
    const val MIN_SAVE_INTERVAL_MS: Long = 1_000L

    /** 距上次已保存位置的最小位移（毫秒）；位移不足视为进度抖动 / 微调，不触发保存。 */
    const val MIN_SAVE_DISPLACEMENT_MS: Long = 5_000L

    /** 距片尾的余量（毫秒）；结束位置落在该余量内视为已看完，不再标记可续播。 */
    const val ENDING_MARGIN_MS: Long = 5_000L

    /**
     * 兜底取值理由：既有 `VideoPlayService.upPlayProgress` 以 500ms 轮询一次进度，落盘节流间隔取
     * 1000ms（两轮询至多存一次）；最小位移 5000ms 避免进度条微调 / 抖动反复写库；片尾余量 5000ms 与
     * 位移档同量级。规格切片（切片-01～27、落文-原文-03）未给视频进度保存条文，以上为派单规则下的兜底档位。
     */
    @Suppress("unused")
    const val POLICY_FALLBACK_NOTE: String = "兜底档位：规格无视频进度条文，B 段按真实样本复核"
}

/**
 * 播放 / 续播状态封闭集合；七个分支覆盖派单要求的「未开始 / 就绪 / 播放中 / 暂停 / 缓冲 / 出错 / 已结束」。
 *
 * 〔位置口径〕`savedPositionMs` 为最近一次通过节流裁决、应被上层落盘的位置；`positionMs` 为当前实时位置；
 * 时长未知时 `durationMs` 为 null，续播位置延迟到时长确定后再裁决钳制。
 */
sealed class PlaybackResumeState {

    /** 未开始：会话尚未就绪；`pendingResumeMs` 为持久化待恢复位置（时长未知，待就绪 / 时长回填后裁决）。 */
    data class NotStarted(
        val pendingResumeMs: Long? = null,
    ) : PlaybackResumeState()

    /** 就绪：资源可播；`resumePositionMs` 为本次会话裁决后的起播位置；时长未知时 `durationMs` 为 null。 */
    data class Ready(
        val resumePositionMs: Long,
        val durationMs: Long? = null,
    ) : PlaybackResumeState()

    /** 播放中：`positionMs` 实时位置，`savedPositionMs` 最近落盘位置，`lastSavedAtMs` 上次落盘时刻（-1 表示未落过）。 */
    data class Playing(
        val positionMs: Long,
        val savedPositionMs: Long,
        val lastSavedAtMs: Long,
        val durationMs: Long? = null,
    ) : PlaybackResumeState()

    /** 暂停：保留暂停位置与最近落盘位置；暂停为显式保存时机。 */
    data class Paused(
        val positionMs: Long,
        val savedPositionMs: Long,
        val lastSavedAtMs: Long,
        val durationMs: Long? = null,
    ) : PlaybackResumeState()

    /** 缓冲：等待数据；保留缓冲前位置，缓冲期间不裁决落盘。 */
    data class Buffering(
        val positionMs: Long,
        val savedPositionMs: Long,
        val lastSavedAtMs: Long,
        val durationMs: Long? = null,
    ) : PlaybackResumeState()

    /** 出错：携带原因码；出错不清进度，`positionMs` / `savedPositionMs` 保留出错前值。 */
    data class Failed(
        val reason: PlaybackErrorReason,
        val positionMs: Long,
        val savedPositionMs: Long,
        val lastSavedAtMs: Long,
        val durationMs: Long? = null,
    ) : PlaybackResumeState()

    /** 已结束：`resumable` 标记是否可续播（false 表示已看完，重播从头开始）；`endPositionMs` 为结束位置。 */
    data class Completed(
        val resumable: Boolean,
        val endPositionMs: Long,
        val durationMs: Long? = null,
    ) : PlaybackResumeState()
}

/**
 * 出错原因码封闭集合；边界用显式分支带可读细节，不用 null / 默认值兜底。
 */
sealed class PlaybackErrorReason {

    /** 资源 / 链接不可用（解析失败、地址为空、源返回空正文等）。 */
    data class SourceUnavailable(val detail: String) : PlaybackErrorReason()

    /** 媒体解码失败（格式不支持、流损坏、渲染报错等）。 */
    data class DecodeFailure(val detail: String) : PlaybackErrorReason()

    /** 网络错误（断网、超时、连接被重置等）。 */
    data class NetworkFailure(val detail: String) : PlaybackErrorReason()

    /** 其余未归类错误；`detail` 为可读描述，禁止留空串。 */
    data class UnknownFailure(val detail: String) : PlaybackErrorReason()
}

/**
 * 状态迁移事件封闭集合；播放控制层只能把播放器回调翻译成这里的对象，迁移规则全部归 [PlaybackResumeMachine]。
 */
sealed class PlaybackResumeEvent {

    /** 资源就绪：时长未知传 `durationMs=null`；无持久化续播位置传 `storedResumeMs=null`。 */
    data class SourceReady(
        val durationMs: Long?,
        val storedResumeMs: Long?,
    ) : PlaybackResumeEvent()

    /** 就绪后时长才确定；此前延迟裁决的续播位置在本事件到达后钳制到边界。 */
    data class DurationKnown(val durationMs: Long) : PlaybackResumeEvent()

    /** 开始播放。 */
    data object Play : PlaybackResumeEvent()

    /** 暂停；`atTimeMs` 为暂停时刻（由接线层注入时钟值）。 */
    data class Pause(val atTimeMs: Long) : PlaybackResumeEvent()

    /** 进度回调：`positionMs` 当前位置，`atTimeMs` 回调时刻；节流裁决是否落盘。 */
    data class PositionTick(
        val positionMs: Long,
        val atTimeMs: Long,
    ) : PlaybackResumeEvent()

    /** 进入缓冲。 */
    data object StartBuffering : PlaybackResumeEvent()

    /** 缓冲结束，回到播放。 */
    data object EndBuffering : PlaybackResumeEvent()

    /** 出错；携带原因码。 */
    data class Fail(val reason: PlaybackErrorReason) : PlaybackResumeEvent()

    /** 自然播放到结尾。 */
    data object Complete : PlaybackResumeEvent()

    /** 已结束后重播。 */
    data object Replay : PlaybackResumeEvent()

    /** 出错后重试。 */
    data object Retry : PlaybackResumeEvent()
}

/**
 * 归并裁决出的落盘动作；状态机只出决策，真正写库 / seek 由接线层执行。
 */
sealed class ResumeAction {

    /** 应把 `positionMs` 落盘（节流通过 / 显式保存时机）。 */
    data class SavePosition(val positionMs: Long) : ResumeAction()

    /** 状态推进但不落盘。 */
    data object Keep : ResumeAction()

    /** 事件被拦截：非法迁移，状态原样；`reason` 说明拦截原因。 */
    data class Rejected(val reason: String) : ResumeAction()
}

/**
 * 归并结果：下一态 + 落盘动作。
 *
 * @param next 迁移后的状态；非法迁移时保持入参原态
 * @param action 接线层应执行的动作（落盘 / 保持 / 拦截）
 */
data class ReduceResult(
    val next: PlaybackResumeState,
    val action: ResumeAction,
)
