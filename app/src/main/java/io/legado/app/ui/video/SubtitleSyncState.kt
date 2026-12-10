package io.legado.app.ui.video

/**
 * 字幕时序对齐的纯状态集合（不接播放器实例、不碰字幕解析器与 MediaPlayer / ExoPlayer 类型）。
 *
 * 〔为什么需要本文件〕接线层把字幕轨段表与播放位置翻译成 [SubtitleSyncEvent]，「位置 × 段表 × 偏移 →
 * 命中段 / 间隙 / 拒绝」的裁决全部收口在 [SubtitleSynchronizer]；本文件只登记段模型、状态语义、原因码与
 * 集中阈值，视觉层与播放器层不得自行改状态。纯 Kotlin，无平台依赖。
 *
 * 〔边界〕本文件不持有播放器、不读时钟（位置由事件入参注入）、不做 IO；时间单位一律毫秒（Long）。
 * 段区间口径为半开区间 `[startMs, endMs)`：恰落在 `endMs` 上不算本段，落入下一段或间隙。
 */

/**
 * 字幕对齐的集中阈值表；规格切片 01–27 与落文-原文 03–09 均无字幕对轨条文，下列数值为兜底档位
 * （理由写在各项 KDoc），B 段可用真实字幕样本复核后回改本表。
 */
object SubtitleSyncPolicy {

    /**
     * 整体偏移校正的允许上限（毫秒，绝对值）；|offsetMs| 超过本值判越界拒绝，不改动既有偏移。
     *
     * 兜底取值理由：规格切片无字幕对轨档位；人耳 / 人眼可感知的字幕错位通常在 ±250ms 内，手动对轨
     * 微调一般不超过半秒，故兜底取 ±500ms 一档覆盖常用微调，超出视为轨表本身错位、需重对齐而非
     * 小偏移。B 段按真实样本复核；调参只改本常量一处。
     */
    const val MAX_OFFSET_MS: Long = 500L

    /**
     * 兜底说明登记位：规格无字幕对轨条文，[MAX_OFFSET_MS] 为派单规则下的兜底档位，非产品规格原值。
     */
    @Suppress("unused")
    const val POLICY_FALLBACK_NOTE: String = "兜底档位：规格无字幕对轨条文，B 段按真实样本复核"
}

/**
 * 一条字幕段：起始毫秒、结束毫秒、文本键（文本内容本身由上层按键取回，本状态机不持有正文）。
 *
 * @param startMs 段起始毫秒（含于半开区间内）
 * @param endMs 段结束毫秒（不含于半开区间内）
 * @param textKey 上层取回字幕正文所用的稳定键；不能为空串
 */
data class SubtitleCue(
    val startMs: Long,
    val endMs: Long,
    val textKey: String,
)

/**
 * 对齐裁决的封闭状态集合。
 *
 * 〔共同字段〕`cues` 为当前已通过校验、按起始升序保存的段表（拒绝态也保留触发前的段表，便于复核）；
 * `offsetMs` 为当前整体偏移毫秒：正值表示字幕向后推迟，负值表示字幕提前；段表实际生效区间为
 * `[startMs + offsetMs, endMs + offsetMs)`。
 */
sealed class SubtitleSyncState {

    /** 已对齐：`cue` 为当前位置命中的段，`positionMs` 为查询位置（已叠加当前偏移后的裁决位置口径见 KDoc）。 */
    data class Aligned(
        val cue: SubtitleCue,
        val positionMs: Long,
        override val cues: List<SubtitleCue>,
        override val offsetMs: Long,
    ) : SubtitleSyncState()

    /** 偏移中：整体偏移刚被校正或复位，`offsetMs` 为当前生效偏移；`positionMs` 为最近一次查询位置（无则 null）。 */
    data class Adjusting(
        override val offsetMs: Long,
        override val cues: List<SubtitleCue>,
        val positionMs: Long?,
    ) : SubtitleSyncState()

    /** 无字幕：当前位置落在段间间隙或轨表为空；`positionMs` 为查询位置。 */
    data class NoSubtitle(
        val positionMs: Long,
        override val cues: List<SubtitleCue>,
        override val offsetMs: Long,
    ) : SubtitleSyncState()

    /** 越界拒绝：位置 / 偏移 / 段时间非法，携带原因码；状态保留拒绝前的段表与偏移。 */
    data class OutOfBounds(
        val reason: SyncRejectReason,
        override val cues: List<SubtitleCue>,
        override val offsetMs: Long,
    ) : SubtitleSyncState()

    /** 重叠拒绝：段表存在无法按「取先」消解的完全重合冲突，携带原因码。 */
    data class OverlapRejected(
        val reason: SyncRejectReason,
        override val cues: List<SubtitleCue>,
        override val offsetMs: Long,
    ) : SubtitleSyncState()

    /** 失败：字幕轨不可用 / 解析失败等不可恢复错误，携带原因码。 */
    data class Failed(
        val reason: SyncRejectReason,
        override val cues: List<SubtitleCue>,
        override val offsetMs: Long,
    ) : SubtitleSyncState()

    /** 当前整体偏移毫秒；拒绝 / 失败态沿用拒绝前偏移。 */
    abstract val offsetMs: Long

    /** 当前已校验段表副本。 */
    abstract val cues: List<SubtitleCue>
}

/**
 * 拒绝 / 失败原因码封闭集合；边界用显式分支带可读细节，不用 null / 默认值兜底。
 */
sealed class SyncRejectReason {

    /** 段起始时间为负（`startMs < 0`）；`detail` 记录问题段的文本键与起始毫秒。 */
    data class NegativeTime(val detail: String) : SyncRejectReason()

    /** 段时长非正（`endMs <= startMs`，含零时长与倒退时长）；`detail` 记录问题段键与起止毫秒。 */
    data class ZeroDuration(val detail: String) : SyncRejectReason()

    /** 偏移校正超出允许上限；`attemptedOffsetMs` 为请求偏移，`limitMs` 为当前上限常量。 */
    data class OffsetOutOfBounds(
        val attemptedOffsetMs: Long,
        val limitMs: Long,
    ) : SyncRejectReason()

    /** 查询位置越出字幕轨时间范围（负值或晚于末段结束）；`positionMs` 为越界位置，`detail` 说明方向。 */
    data class PositionOutOfBounds(
        val positionMs: Long,
        val detail: String,
    ) : SyncRejectReason()

    /** 段表存在完全重合（同起同止）的冲突段；`detail` 记录冲突段键。 */
    data class OverlapConflict(val detail: String) : SyncRejectReason()

    /** 字幕轨解析 / 加载失败（空正文、格式不支持、源返回不可解析内容等）。 */
    data class TrackFailure(val detail: String) : SyncRejectReason()

    /** 其余未归类错误；`detail` 为可读描述，禁止留空串。 */
    data class UnknownFailure(val detail: String) : SyncRejectReason()
}

/**
 * 状态迁移事件封闭集合；接线层只能把播放器 / 字幕轨回调翻译成这里的对象，迁移规则全部归
 * [SubtitleSynchronizer]。
 */
sealed class SubtitleSyncEvent {

    /** 字幕轨段表就绪；`cues` 为解析层给出的原始段表，空表表示本轨无字幕。 */
    data class CuesLoaded(val cues: List<SubtitleCue>) : SubtitleSyncEvent()

    /** 位置查询：`positionMs` 为当前播放位置（由接线层注入时钟值），机器按当前偏移裁决命中段。 */
    data class Query(val positionMs: Long) : SubtitleSyncEvent()

    /** 整体偏移校正请求：`offsetMs` 为目标偏移毫秒；阈值内生效，超出拒绝且不改动既有偏移。 */
    data class ApplyOffset(val offsetMs: Long) : SubtitleSyncEvent()

    /** 复位整体偏移为 0。 */
    data object ResetOffset : SubtitleSyncEvent()

    /** 字幕轨失败；携带原因码。 */
    data class Fail(val reason: SyncRejectReason) : SubtitleSyncEvent()
}

/**
 * 归并裁决出的动作；状态机只出决策，真正上屏 / seek 由接线层执行。
 */
sealed class SyncAction {

    /** 应把 `cue` 作为当前字幕段上屏。 */
    data class ShowCue(val cue: SubtitleCue) : SyncAction()

    /** 状态推进但不改变上屏内容。 */
    data object Keep : SyncAction()

    /** 事件被拦截：非法迁移或越界拒绝，状态原样；`reason` 说明拦截原因。 */
    data class Rejected(val reason: SyncRejectReason) : SyncAction()
}

/**
 * 归并结果：下一态 + 接线层应执行的动作。
 *
 * @param next 迁移后的状态；非法迁移时保持入参原态
 * @param action 接线层应执行的动作（上屏 / 保持 / 拦截）
 */
data class SyncResult(
    val next: SubtitleSyncState,
    val action: SyncAction,
)
