package io.legado.app.core.host.tourstep

/** 总步数合法下界。 */
private const val MIN_STEPS = 1

/** 总步数合法上界；引导过长超出即钳位。 */
private const val MAX_STEPS = 100

/**
 * 状态机回执：下一态 + 标记 + 可读原因；被拒时状态保持原样。
 *
 * @param state 迁移后的步骤快照
 * @param mark 判定标记；INVALID / REJECTED 时 [reason] 非空
 * @param reason 拦截原因；正常通过为 null
 */
data class TourstepResult(
    val state: TourstepState,
    val mark: TourstepMark,
    val reason: String?,
)

/**
 * 新手引导步骤推进状态机（纯 JVM，无渲染、无系统时钟、无 IO）。
 *
 * 迁移口径：
 * - Begin 总步数小于 1 驳回；大于上界钳到上界并计 clamped。
 * - Next 未开始或已完成再前进：驳回；末步 Next 置完成标记、余量归 0。
 * - Back 首步再回退：驳回；回退后完成标记解除。
 * - Skip 置完成标记、序号落到末步、余量归 0，记跳过。
 * - remaining = 总步数 - 当前序号（含当前步）；走完记 0。
 */
class TourstepHost {

    private var total: Int = 0
    private var current: Int = 0
    private var finished: Boolean = false
    private var backed: Boolean = false
    private var skipped: Boolean = false
    private var hasInvalid: Boolean = false
    private var clamped: Boolean = false
    private val recorder = TourstepStatsRecorder()

    /** 投递一个推进事件，返回迁移回执。 */
    fun accept(event: TourstepEvent): TourstepResult {
        recorder.recordEvent()
        return when (event) {
            is TourstepEvent.Begin -> onBegin(event.totalSteps)
            is TourstepEvent.Next -> onNext()
            is TourstepEvent.Back -> onBack()
            is TourstepEvent.Skip -> onSkip()
            is TourstepEvent.Reset -> onReset()
        }
    }

    /** 当前累计统计只读快照。 */
    fun stats(): TourstepStats = recorder.snapshot()

    /** 当前步骤只读快照。 */
    fun state(): TourstepState = TourstepState(
        total,
        current,
        remaining(),
        finished,
        backed,
    )

    /** 当前宿主显式状态。 */
    fun stage(): TourstepStage = refreshStage()

    private fun remaining(): Int = if (total == 0) 0 else total - current

    private fun onBegin(raw: Int): TourstepResult {
        if (raw < MIN_STEPS) {
            recorder.recordInvalid()
            hasInvalid = true
            return TourstepResult(state(), TourstepMark.INVALID, "总步数小于 1，引导未开始")
        }
        val clamped = raw > MAX_STEPS
        total = raw.coerceIn(MIN_STEPS, MAX_STEPS)
        current = 0
        finished = false
        backed = false
        skipped = false
        this.clamped = clamped
        if (clamped) {
            recorder.recordClamped()
        }
        val mark = if (clamped) TourstepMark.CLAMPED else TourstepMark.OK
        return TourstepResult(state(), mark, null)
    }

    private fun onNext(): TourstepResult {
        if (total == 0) {
            recorder.recordRejected()
            return TourstepResult(state(), TourstepMark.REJECTED, "尚未开始引导，前进被驳回")
        }
        if (finished) {
            recorder.recordRejected()
            return TourstepResult(state(), TourstepMark.REJECTED, "引导已完成，前进被驳回")
        }
        if (current == total - 1) {
            finished = true
            recorder.recordCompleted()
        } else {
            current++
        }
        return TourstepResult(state(), TourstepMark.OK, null)
    }

    private fun onBack(): TourstepResult {
        if (total == 0) {
            recorder.recordRejected()
            return TourstepResult(state(), TourstepMark.REJECTED, "尚未开始引导，回退被驳回")
        }
        if (current == 0) {
            recorder.recordRejected()
            return TourstepResult(state(), TourstepMark.REJECTED, "已在首步，回退被驳回")
        }
        current--
        finished = false
        backed = true
        skipped = false
        recorder.recordBacked()
        return TourstepResult(state(), TourstepMark.OK, null)
    }

    private fun onSkip(): TourstepResult {
        if (total == 0) {
            recorder.recordRejected()
            return TourstepResult(state(), TourstepMark.REJECTED, "尚未开始引导，跳过被驳回")
        }
        skipped = true
        finished = true
        current = total - 1
        recorder.recordSkipped()
        return TourstepResult(state(), TourstepMark.OK, null)
    }

    private fun onReset(): TourstepResult {
        total = 0
        current = 0
        finished = false
        backed = false
        skipped = false
        hasInvalid = false
        clamped = false
        return TourstepResult(state(), TourstepMark.OK, null)
    }

    private fun refreshStage(): TourstepStage = when {
        total == 0 -> TourstepStage.Empty
        skipped -> TourstepStage.Failed
        hasInvalid || clamped -> TourstepStage.Degraded
        else -> TourstepStage.Ready
    }
}
