package io.legado.app.core.host.tourblank

/**
 * 状态机回执：下一态 + 标记 + 可读原因；被拒时状态保持原样。
 *
 * @param state 迁移后的空态快照
 * @param mark 判定标记；INVALID / REJECTED 时 [reason] 非空
 * @param reason 拦截原因；正常通过为 null
 */
data class TourblankResult(
    val state: TourblankState,
    val mark: TourblankMark,
    val reason: String?,
)

/**
 * 新手引导空态裁决状态机（纯 JVM，无渲染、无系统时钟、无 IO）。
 *
 * 迁移口径：
 * - 三类空态各对应固定文案键与建议短语；文案键不随目标标识变化。
 * - Unmounted 必须带非空目标标识；缺标识整次驳回，计 invalid。
 * - None / Completed 忽略目标标识；传入也不落快照。
 * - 未挂载空态呈降级提示；非法输入进入 Failed。
 */
class TourblankHost {

    private var kind: TourblankKind? = null
    private var copyKey: String = ""
    private var suggestion: String = ""
    private var targetId: String? = null
    private var evaluated: Boolean = false
    private var hasInvalid: Boolean = false
    private val recorder = TourblankStatsRecorder()

    /** 投递一个空态事件，返回迁移回执。 */
    fun accept(event: TourblankEvent): TourblankResult {
        recorder.recordEvent()
        return when (event) {
            is TourblankEvent.Evaluate -> onEvaluate(event.kind, event.targetId)
            is TourblankEvent.Reset -> onReset()
        }
    }

    /** 当前累计统计只读快照。 */
    fun stats(): TourblankStats = recorder.snapshot()

    /** 当前空态只读快照。 */
    fun state(): TourblankState = TourblankState(kind, copyKey, suggestion, targetId, evaluated)

    /** 当前宿主显式状态。 */
    fun stage(): TourblankStage = refreshStage()

    private fun onEvaluate(rawKind: TourblankKind, rawTargetId: String?): TourblankResult {
        if (rawKind == TourblankKind.Unmounted &&
            (rawTargetId == null || rawTargetId.isBlank())
        ) {
            recorder.recordInvalid()
            hasInvalid = true
            return TourblankResult(state(), TourblankMark.INVALID, "未挂载空态缺少目标标识，裁决未采纳")
        }
        evaluated = true
        kind = rawKind
        copyKey = copyKeyFor(rawKind)
        suggestion = suggestionFor(rawKind)
        targetId = if (rawKind == TourblankKind.Unmounted) rawTargetId?.trim() else null
        when (rawKind) {
            TourblankKind.None -> recorder.recordNone()
            TourblankKind.Completed -> recorder.recordCompleted()
            TourblankKind.Unmounted -> recorder.recordUnmounted()
        }
        return TourblankResult(state(), TourblankMark.OK, null)
    }

    private fun onReset(): TourblankResult {
        kind = null
        copyKey = ""
        suggestion = ""
        targetId = null
        evaluated = false
        hasInvalid = false
        return TourblankResult(state(), TourblankMark.OK, null)
    }

    private fun copyKeyFor(kind: TourblankKind): String = when (kind) {
        TourblankKind.None -> "tour.blank.none"
        TourblankKind.Completed -> "tour.blank.completed"
        TourblankKind.Unmounted -> "tour.blank.unmounted"
    }

    private fun suggestionFor(kind: TourblankKind): String = when (kind) {
        TourblankKind.None -> "去书架选一本开始阅读"
        TourblankKind.Completed -> "可在设置中重新查看引导"
        TourblankKind.Unmounted -> "目标控件尚未挂载，稍后重试"
    }

    private fun refreshStage(): TourblankStage = when {
        hasInvalid -> TourblankStage.Failed
        !evaluated -> TourblankStage.Empty
        kind == TourblankKind.Unmounted -> TourblankStage.Degraded
        else -> TourblankStage.Ready
    }
}
