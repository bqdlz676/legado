package io.legado.app.core.host.spinetik

/** 进度合法下界。 */
private const val MIN_PROGRESS = 0

/** 进度合法上界（千分比）。 */
private const val MAX_PROGRESS = 1000

/** 描边宽度最小像素。 */
private const val MIN_STROKE = 2

/** 描边宽度最大像素。 */
private const val MAX_STROKE = 6

/** 文案键：字册为空。 */
private const val KEY_GLYPHS = "spine.tik.glyphs"

/** 文案键：进度越界。 */
private const val KEY_PROGRESS = "spine.tik.progress"

/** 文案键：尚未起刻。 */
private const val KEY_IDLE = "spine.tik.idle"

/** 文案键：刻制进行中。 */
private const val KEY_CARVING = "spine.tik.carving"

/** 文案键：刻满。 */
private const val KEY_DONE = "spine.tik.done"

/**
 * 刻字回执：下一态 + 标记 + 可读原因。
 *
 * @param state 迁移后的进度快照
 * @param mark 判定标记；INVALID / REJECTED 时 [reason] 非空
 * @param reason 拦截或降级原因；刻满为空串
 */
data class SpinetikResult(
    val state: SpinetikState,
    val mark: SpinetikMark,
    val reason: String,
)

/**
 * 书脊刻字进度宿主（纯 JVM，无渲染、无系统时钟、无 IO）。
 *
 * 裁决口径（按优先级先后）：
 * - 字册字数非正：失败态，文案键 [KEY_GLYPHS]，建议先载入书名。
 * - 进度越出 0–1000：失败态，文案键 [KEY_PROGRESS]，按零进度回退。
 * - 进度为零：空态，未起刻，三项产出全为零。
 * - 进度为一千：就绪态，刻满，描边取最宽。
 * - 其余进度：降级态，刻制进行中，描边随局部进度渐粗。
 */
class SpinetikHost {

    private var progress: Int = 0
    private var totalGlyphs: Int = 0
    private var outcome: SpinetikOutcome = SpinetikOutcome(0, 0, 0, -1, KEY_DONE, "", SpinetikStage.Ready)
    private var reason: String = ""
    private val recorder = SpinetikStatsRecorder()

    /** 投递一个刻字事件，返回迁移回执。 */
    fun accept(event: SpinetikEvent): SpinetikResult {
        recorder.recordEvent()
        return when (event) {
            is SpinetikEvent.Assess -> onAssess(event.progress, event.totalGlyphs)
            is SpinetikEvent.Reset -> onReset()
        }
    }

    /** 当前累计统计只读快照。 */
    fun stats(): SpinetikStats = recorder.snapshot()

    /** 当前进度只读快照。 */
    fun state(): SpinetikState = SpinetikState(progress, totalGlyphs, outcome, reason)

    /** 当前宿主显式状态。 */
    fun stage(): SpinetikStage = outcome.stage

    private fun onAssess(rawProgress: Int, glyphs: Int): SpinetikResult {
        progress = rawProgress
        totalGlyphs = glyphs
        when {
            glyphs <= 0 -> {
                outcome = SpinetikOutcome(0, 0, 0, -1, KEY_GLYPHS, "刻字字册为空，先载入书名再排刻", SpinetikStage.Failed)
                reason = "字册字数非正，刻制失败"
                recorder.recordFailed()
                return SpinetikResult(state(), SpinetikMark.INVALID, reason)
            }
            rawProgress < MIN_PROGRESS || rawProgress > MAX_PROGRESS -> {
                outcome = SpinetikOutcome(0, 0, 0, -1, KEY_PROGRESS, "进度越界，按零进度回退", SpinetikStage.Failed)
                reason = "进度不在 0–1000 区间，刻制失败"
                recorder.recordFailed()
                return SpinetikResult(state(), SpinetikMark.INVALID, reason)
            }
            rawProgress == MIN_PROGRESS -> {
                outcome = SpinetikOutcome(0, 0, 0, -1, KEY_IDLE, "尚未起刻，等待排版就绪", SpinetikStage.Empty)
                reason = "进度为零，进入未起刻空态"
                recorder.recordEmpty()
                return SpinetikResult(state(), SpinetikMark.REJECTED, reason)
            }
            rawProgress == MAX_PROGRESS -> {
                val carved = glyphs
                outcome = SpinetikOutcome(carved, MAX_STROKE, MAX_PROGRESS, glyphs - 1, KEY_DONE, "", SpinetikStage.Ready)
                reason = ""
                recorder.recordReady()
                return SpinetikResult(state(), SpinetikMark.OK, reason)
            }
            else -> {
                val carved = rawProgress * glyphs / MAX_PROGRESS
                val local = rawProgress % MAX_PROGRESS
                val stroke = MIN_STROKE + local * (MAX_STROKE - MIN_STROKE) / MAX_PROGRESS
                val gold = if (glyphs > 0) carved * MAX_PROGRESS / glyphs else 0
                val current = if (carved > 0) carved - 1 else -1
                outcome = SpinetikOutcome(carved, stroke, gold, current, KEY_CARVING, "刻制进行中，描边随进度渐粗", SpinetikStage.Degraded)
                reason = "进度介于起刻与刻满之间，刻制中"
                recorder.recordDegraded()
                return SpinetikResult(state(), SpinetikMark.CLAMPED, reason)
            }
        }
    }

    private fun onReset(): SpinetikResult {
        progress = 0
        totalGlyphs = 0
        outcome = SpinetikOutcome(0, 0, 0, -1, KEY_DONE, "", SpinetikStage.Ready)
        reason = ""
        return SpinetikResult(state(), SpinetikMark.OK, "")
    }
}
