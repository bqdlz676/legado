package io.legado.app.core.host.tagblank

/**
 * 便签空态 · 诊断迁移器（纯 JVM，可单测；为什么这样做：事件进、文案快照出，
 * 三类空态的键与建议收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、
 * 不碰平台类型、全整数运算，无 null 兜底）。
 *
 * 口径要点：
 * - ① 优先级：条长为零 → 字高非法 → 粘力为零；命中前者不再看后者。
 * - ② 同一空态连续复现达阈值转 Degraded；其余空态落 Empty；三项齐全落 Ready。
 * - ③ 任一入参为负进 Failed；Failed 下动作被拒；连续相同输入幂等。
 * - ④ 四态 Ready / Degraded / Empty / Failed 封闭，文案键与建议键恒有值。
 */
class TagblankHost {

    private companion object {
        /** 反复出现阈值：同一空态连续上报达该值转 Degraded（判据②）。 */
        const val RECURRING_AT = 3

        /** 幂等比对的哨兵：尚未携入参数时用 −1，避免可空字段。 */
        const val RAW_NONE = -1
    }

    /** 当前空态快照（不可变，外部只读）。 */
    var state: BlankSnapshot = BlankSnapshot(
        kind = BlankKind.None,
        copyKey = "",
        suggestion = "",
        reportCount = 0,
        nowMs = 0L,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: BlankStage = BlankStage.Empty
        private set

    /** Failed 原因；常规态为空串，不用 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: BlankMark = BlankMark.OK
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: TagblankStats = TagblankStats.Empty
        private set

    /** 上一条空态类别；连续复现计数用。 */
    private var lastKind: BlankKind = BlankKind.None

    /** 当前类别连续上报次数。 */
    private var repeatCount: Int = 0

    /** 上一条原始条长；幂等比对用，哨兵 −1 表示未携入。 */
    private var lastRawLength: Int = RAW_NONE

    /** 上一条原始字高；幂等比对用，哨兵 −1 表示未携入。 */
    private var lastRawHeight: Int = RAW_NONE

    /** 上一条原始粘力；幂等比对用，哨兵 −1 表示未携入。 */
    private var lastRawAdhesion: Int = RAW_NONE

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: BlankEvent): BlankSnapshot {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is BlankEvent.Diagnose -> onDiagnose(
                event.stripLength,
                event.charHeight,
                event.adhesion,
                event.nowMs,
            )
            is BlankEvent.Reset -> onReset()
        }
    }

    private fun onDiagnose(
        rawLength: Int,
        rawHeight: Int,
        rawAdhesion: Int,
        nowMs: Long,
    ): BlankSnapshot {
        if (stage == BlankStage.Failed) {
            return reject()
        }
        if (rawLength < 0 || rawHeight < 0 || rawAdhesion < 0) {
            fail("空态参数非法：length=$rawLength height=$rawHeight adhesion=$rawAdhesion")
            return state
        }
        stats = stats.copy(lastSeenMs = nowMs)

        if (rawLength == lastRawLength && rawHeight == lastRawHeight && rawAdhesion == lastRawAdhesion) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = BlankMark.IDEMPOTENT
            return publish(nowMs)
        }
        lastRawLength = rawLength
        lastRawHeight = rawHeight
        lastRawAdhesion = rawAdhesion

        val kind = resolveKind(rawLength, rawHeight, rawAdhesion)
        repeatCount = if (kind == lastKind) repeatCount + 1 else 1
        lastKind = kind

        when (kind) {
            BlankKind.None -> {
                lastMark = BlankMark.OK
                stats = stats.copy(successCount = stats.successCount + 1)
                stage = BlankStage.Ready
            }
            else -> {
                if (repeatCount >= RECURRING_AT) {
                    stats = stats.copy(degradedCount = stats.degradedCount + 1)
                    lastMark = BlankMark.RECURRING
                    stage = BlankStage.Degraded
                } else {
                    stats = stats.copy(emptyCount = stats.emptyCount + 1)
                    lastMark = BlankMark.REPORT
                    stage = BlankStage.Empty
                }
            }
        }
        return publish(nowMs)
    }

    private fun onReset(): BlankSnapshot {
        lastKind = BlankKind.None
        repeatCount = 0
        lastRawLength = RAW_NONE
        lastRawHeight = RAW_NONE
        lastRawAdhesion = RAW_NONE
        stage = BlankStage.Empty
        reason = ""
        lastMark = BlankMark.RESET
        return publish(0L)
    }

    /** 空态优先级判定：条长为零 → 字高非法 → 粘力为零（判据①）。 */
    private fun resolveKind(length: Int, height: Int, adhesion: Int): BlankKind = when {
        length == 0 -> BlankKind.StripZero
        height <= 0 -> BlankKind.HeightInvalid
        adhesion == 0 -> BlankKind.AdhesionZero
        else -> BlankKind.None
    }

    private fun reject(): BlankSnapshot {
        lastMark = BlankMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish(state.nowMs)
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = BlankStage.Failed
        lastMark = BlankMark.INVALID
        stats = stats.copy(failedCount = stats.failedCount + 1)
    }

    private fun publish(nowMs: Long): BlankSnapshot {
        state = BlankSnapshot(
            kind = lastKind,
            copyKey = copyKeyOf(lastKind),
            suggestion = suggestionOf(lastKind),
            reportCount = repeatCount,
            nowMs = nowMs,
        )
        return state
    }

    /** 各类空态对应文案键；无空态给正常键，非法兜底不落空串。 */
    private fun copyKeyOf(kind: BlankKind): String = when (kind) {
        BlankKind.StripZero -> KEY_STRIP_ZERO
        BlankKind.HeightInvalid -> KEY_HEIGHT_INVALID
        BlankKind.AdhesionZero -> KEY_ADHESION_ZERO
        BlankKind.None -> KEY_OK
    }

    /** 各类空态对应建议键；无空态给无建议键。 */
    private fun suggestionOf(kind: BlankKind): String = when (kind) {
        BlankKind.StripZero -> SUG_STRIP_ZERO
        BlankKind.HeightInvalid -> SUG_HEIGHT
        BlankKind.AdhesionZero -> SUG_ADHESION
        BlankKind.None -> SUG_NONE
    }

    companion object {
        const val KEY_STRIP_ZERO = "tag.blank.strip_zero"
        const val KEY_HEIGHT_INVALID = "tag.blank.height_invalid"
        const val KEY_ADHESION_ZERO = "tag.blank.adhesion_zero"
        const val KEY_OK = "tag.blank.ok"

        const val SUG_STRIP_ZERO = "tag.blank.sug_add_length"
        const val SUG_HEIGHT = "tag.blank.sug_fix_height"
        const val SUG_ADHESION = "tag.blank.sug_replace_note"
        const val SUG_NONE = "tag.blank.sug_none"
    }
}
