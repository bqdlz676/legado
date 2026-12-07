package io.legado.app.core.host.spineblank2

/** 书脊宽度合法下界；窄于此值落降级空态。 */
private const val MIN_WIDTH = 24

/** 字号合法下界；低于此值落失败态。 */
private const val MIN_FONT = 1

/** 字号合法上界；高于此值落失败态。 */
private const val MAX_FONT = 40

/** 文案键：书名为空。 */
private const val KEY_TITLE = "spine.blank2.title"

/** 文案键：书脊过窄。 */
private const val KEY_NARROW = "spine.blank2.narrow"

/** 文案键：字号过大。 */
private const val KEY_FONT = "spine.blank2.font"

/** 文案键：就绪可排布。 */
private const val KEY_READY = "spine.blank2.ready"

/**
 * 空态回执：下一态 + 标记 + 可读原因。
 *
 * @param state 迁移后的空态快照
 * @param mark 判定标记；INVALID / REJECTED 时 [reason] 非空
 * @param reason 拦截或降级原因；正常通过为空串
 */
data class Spineblank2Result(
    val state: Spineblank2State,
    val mark: Spineblank2Mark,
    val reason: String,
)

/**
 * 书脊三空态裁决宿主（纯 JVM，无渲染、无系统时钟、无 IO）。
 *
 * 裁决口径（按优先级先后）：
 * - 书名去空白后为空：空态，文案键 [KEY_TITLE]，建议先补录书名。
 * - 书脊宽度不足：降级态，文案键 [KEY_NARROW]，建议横排或收窄字距。
 * - 字号越界：失败态，文案键 [KEY_FONT]，建议下调字号或改用封面。
 * - 三项齐备：就绪态，文案键 [KEY_READY]，建议为空串。
 */
class Spineblank2Host {

    private var title: String = ""
    private var spineWidth: Int = 0
    private var fontSize: Int = 0
    private var outcome: Spineblank2Outcome = Spineblank2Outcome(KEY_READY, "", 0, 0, 0, Spineblank2Stage.Ready)
    private var reason: String = ""
    private val recorder = Spineblank2StatsRecorder()

    /** 投递一个裁决事件，返回迁移回执。 */
    fun accept(event: Spineblank2Event): Spineblank2Result {
        recorder.recordEvent()
        return when (event) {
            is Spineblank2Event.Assess -> onAssess(event.title, event.spineWidth, event.fontSize)
            is Spineblank2Event.Reset -> onReset()
        }
    }

    /** 当前累计统计只读快照。 */
    fun stats(): Spineblank2Stats = recorder.snapshot()

    /** 当前裁决只读快照。 */
    fun state(): Spineblank2State = Spineblank2State(title, spineWidth, fontSize, outcome, reason)

    /** 当前宿主显式状态。 */
    fun stage(): Spineblank2Stage = outcome.stage

    private fun onAssess(rawTitle: String, width: Int, font: Int): Spineblank2Result {
        title = rawTitle
        spineWidth = width
        fontSize = font
        val trimmed = rawTitle.trim()
        when {
            trimmed.isEmpty() -> {
                outcome = Spineblank2Outcome(KEY_TITLE, "书名为空，先补录书名或从目录同步", 0, width, font, Spineblank2Stage.Empty)
                reason = "书名去空白后为空，进入空态"
                recorder.recordEmpty()
                return Spineblank2Result(state(), Spineblank2Mark.REJECTED, reason)
            }
            width < MIN_WIDTH -> {
                outcome = Spineblank2Outcome(KEY_NARROW, "书脊过窄，建议改为横排或收窄字距", trimmed.length, width, font, Spineblank2Stage.Degraded)
                reason = "书脊宽度低于下界，排布降级"
                recorder.recordDegraded()
                return Spineblank2Result(state(), Spineblank2Mark.CLAMPED, reason)
            }
            font < MIN_FONT || font > MAX_FONT -> {
                outcome = Spineblank2Outcome(KEY_FONT, "字号过大，下调字号或改用封面排版", trimmed.length, width, font, Spineblank2Stage.Failed)
                reason = "字号越界，竖排刻字失败"
                recorder.recordFailed()
                return Spineblank2Result(state(), Spineblank2Mark.INVALID, reason)
            }
            else -> {
                outcome = Spineblank2Outcome(KEY_READY, "", trimmed.length, width, font, Spineblank2Stage.Ready)
                reason = ""
                recorder.recordReady()
                return Spineblank2Result(state(), Spineblank2Mark.OK, reason)
            }
        }
    }

    private fun onReset(): Spineblank2Result {
        title = ""
        spineWidth = 0
        fontSize = 0
        outcome = Spineblank2Outcome(KEY_READY, "", 0, 0, 0, Spineblank2Stage.Ready)
        reason = ""
        return Spineblank2Result(state(), Spineblank2Mark.OK, "")
    }
}
