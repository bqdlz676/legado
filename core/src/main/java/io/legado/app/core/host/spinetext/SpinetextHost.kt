package io.legado.app.core.host.spinetext

/** 书脊高度合法下界；低于此值落失败态。 */
private const val MIN_HEIGHT = 1

/** 字距合法下界；低于此值落失败态。 */
private const val MIN_PITCH = 1

/** 文案键：书名为空。 */
private const val KEY_EMPTY = "spine.text.empty"

/** 文案键：书名超出书脊容量。 */
private const val KEY_OVERFLOW = "spine.text.overflow"

/** 文案键：书脊高度非法。 */
private const val KEY_HEIGHT = "spine.text.height"

/** 文案键：字距非法。 */
private const val KEY_PITCH = "spine.text.pitch"

/** 文案键：就绪可竖排。 */
private const val KEY_READY = "spine.text.ready"

/**
 * 排版回执：下一态 + 标记 + 可读原因。
 *
 * @param state 迁移后的排版快照
 * @param mark 判定标记；INVALID / REJECTED 时 [reason] 非空
 * @param reason 拦截或降级原因；正常通过为空串
 */
data class SpinetextResult(
    val state: SpinetextState,
    val mark: SpinetextMark,
    val reason: String,
)

/**
 * 书脊竖排刻字排版宿主（纯 JVM，无渲染、无系统时钟、无 IO）。
 *
 * 裁决口径（按优先级先后）：
 * - 书名去空白后为空：空态，文案键 [KEY_EMPTY]，建议先补录书名。
 * - 书脊高度非正：失败态，文案键 [KEY_HEIGHT]，建议退回默认书脊高度。
 * - 字距非正：失败态，文案键 [KEY_PITCH]，建议使用默认字距。
 * - 字数超出容量：降级态，末位字位留给省略号。
 * - 字数不超容量：就绪态，建议为空串。
 */
class SpinetextHost {

    private var title: String = ""
    private var spineHeight: Int = 0
    private var pitch: Int = 0
    private var outcome: SpinetextOutcome = SpinetextOutcome(0, 0, -1, emptyList(), KEY_READY, "", SpinetextStage.Ready)
    private var reason: String = ""
    private val recorder = SpinetextStatsRecorder()

    /** 投递一个排版事件，返回迁移回执。 */
    fun accept(event: SpinetextEvent): SpinetextResult {
        recorder.recordEvent()
        return when (event) {
            is SpinetextEvent.Assess -> onAssess(event.title, event.spineHeight, event.pitch)
            is SpinetextEvent.Reset -> onReset()
        }
    }

    /** 当前累计统计只读快照。 */
    fun stats(): SpinetextStats = recorder.snapshot()

    /** 当前排版只读快照。 */
    fun state(): SpinetextState = SpinetextState(title, spineHeight, pitch, outcome, reason)

    /** 当前宿主显式状态。 */
    fun stage(): SpinetextStage = outcome.stage

    private fun onAssess(rawTitle: String, height: Int, glyphPitch: Int): SpinetextResult {
        title = rawTitle
        spineHeight = height
        pitch = glyphPitch
        val trimmed = rawTitle.trim()
        when {
            trimmed.isEmpty() -> {
                outcome = SpinetextOutcome(0, 0, -1, emptyList(), KEY_EMPTY, "书名为空，先补录书名或从目录同步", SpinetextStage.Empty)
                reason = "书名去空白后为空，进入空态"
                recorder.recordEmpty()
                return SpinetextResult(state(), SpinetextMark.REJECTED, reason)
            }
            height < MIN_HEIGHT -> {
                outcome = SpinetextOutcome(0, trimmed.length, -1, emptyList(), KEY_HEIGHT, "书脊高度非法，退回默认书脊高度", SpinetextStage.Failed)
                reason = "书脊高度非正，排版失败"
                recorder.recordFailed()
                return SpinetextResult(state(), SpinetextMark.INVALID, reason)
            }
            glyphPitch < MIN_PITCH -> {
                outcome = SpinetextOutcome(0, trimmed.length, -1, emptyList(), KEY_PITCH, "字距非法，使用默认竖排字距", SpinetextStage.Failed)
                reason = "字距非正，排版失败"
                recorder.recordFailed()
                return SpinetextResult(state(), SpinetextMark.INVALID, reason)
            }
            else -> {
                val capacity = height / glyphPitch
                val glyphCount = trimmed.length
                val slotCount = if (glyphCount > capacity) capacity else glyphCount
                val positions = mutableListOf<Int>()
                for (i in 0 until slotCount) {
                    positions.add(i * glyphPitch)
                }
                if (glyphCount > capacity) {
                    val ellipsisSlot = capacity - 1
                    outcome = SpinetextOutcome(capacity, glyphCount, ellipsisSlot, positions, KEY_OVERFLOW, "书名过长，末位以省略号收束", SpinetextStage.Degraded)
                    reason = "字数超出容量，省略号占末位字位"
                    recorder.recordDegraded()
                    return SpinetextResult(state(), SpinetextMark.CLAMPED, reason)
                }
                outcome = SpinetextOutcome(capacity, glyphCount, -1, positions, KEY_READY, "", SpinetextStage.Ready)
                reason = ""
                recorder.recordReady()
                return SpinetextResult(state(), SpinetextMark.OK, reason)
            }
        }
    }

    private fun onReset(): SpinetextResult {
        title = ""
        spineHeight = 0
        pitch = 0
        outcome = SpinetextOutcome(0, 0, -1, emptyList(), KEY_READY, "", SpinetextStage.Ready)
        reason = ""
        return SpinetextResult(state(), SpinetextMark.OK, "")
    }
}
