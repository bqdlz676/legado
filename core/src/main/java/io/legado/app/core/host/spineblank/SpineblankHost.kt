package io.legado.app.core.host.spineblank

/** 屏宽合法下界；窄于此值落降级空态。 */
private const val MIN_SCREEN = 48

/** 文案键：书架为空。 */
private const val KEY_EMPTY = "spine.blank.empty"

/** 文案键：屏宽不足。 */
private const val KEY_NARROW = "spine.blank.narrow"

/** 文案键：弧半径非法。 */
private const val KEY_RADIUS = "spine.blank.radius"

/** 文案键：就绪可排布。 */
private const val KEY_READY = "spine.blank.ready"

/**
 * 裁决回执：下一态 + 标记 + 可读原因。
 *
 * @param state 迁移后的空态快照
 * @param mark 判定标记；INVALID / REJECTED 时 [reason] 非空
 * @param reason 拦截或降级原因；正常通过为空串
 */
data class SpineblankResult(
    val state: SpineblankState,
    val mark: SpineblankMark,
    val reason: String,
)

/**
 * 书架空态裁决宿主（纯 JVM，无渲染、无系统时钟、无 IO）。
 *
 * 裁决口径（按优先级先后）：
 * - 本数 <=0：空态，文案键 [KEY_EMPTY]，建议先导入书籍。
 * - 屏宽不足：降级态，文案键 [KEY_NARROW]，建议旋转或收窄间距。
 * - 弧半径非正：失败态，文案键 [KEY_RADIUS]，建议退回平铺排布。
 * - 三项齐备：就绪态，文案键 [KEY_READY]，建议为空串。
 */
class SpineblankHost {

    private var bookCount: Int = 0
    private var screenWidth: Int = 0
    private var radius: Int = 0
    private var outcome: SpineblankOutcome = SpineblankOutcome(KEY_READY, "", SpineblankStage.Ready)
    private var reason: String = ""
    private val recorder = SpineblankStatsRecorder()

    /** 投递一个裁决事件，返回迁移回执。 */
    fun accept(event: SpineblankEvent): SpineblankResult {
        recorder.recordEvent()
        return when (event) {
            is SpineblankEvent.Assess -> onAssess(event.bookCount, event.screenWidth, event.radius)
            is SpineblankEvent.Reset -> onReset()
        }
    }

    /** 当前累计统计只读快照。 */
    fun stats(): SpineblankStats = recorder.snapshot()

    /** 当前裁决只读快照。 */
    fun state(): SpineblankState = SpineblankState(bookCount, screenWidth, radius, outcome, reason)

    /** 当前宿主显式状态。 */
    fun stage(): SpineblankStage = outcome.stage

    private fun onAssess(count: Int, width: Int, rad: Int): SpineblankResult {
        bookCount = count
        screenWidth = width
        radius = rad
        when {
            count <= 0 -> {
                outcome = SpineblankOutcome(KEY_EMPTY, "书架暂无藏书，先从书库导入或扫描本地书籍", SpineblankStage.Empty)
                reason = "书脊数量为零，进入空架态"
                recorder.recordEmpty()
                return SpineblankResult(state(), SpineblankMark.REJECTED, reason)
            }
            width < MIN_SCREEN -> {
                outcome = SpineblankOutcome(KEY_NARROW, "屏宽不足排布，建议旋转屏幕或收窄书脊间距", SpineblankStage.Degraded)
                reason = "屏宽低于下界，排布降级"
                recorder.recordNarrow()
                return SpineblankResult(state(), SpineblankMark.CLAMPED, reason)
            }
            rad <= 0 -> {
                outcome = SpineblankOutcome(KEY_RADIUS, "弧半径非法，退回平铺书脊排布", SpineblankStage.Failed)
                reason = "弧半径非正，弧形排布失败"
                recorder.recordInvalidRadius()
                return SpineblankResult(state(), SpineblankMark.INVALID, reason)
            }
            else -> {
                outcome = SpineblankOutcome(KEY_READY, "", SpineblankStage.Ready)
                reason = ""
                recorder.recordReady()
                return SpineblankResult(state(), SpineblankMark.OK, reason)
            }
        }
    }

    private fun onReset(): SpineblankResult {
        bookCount = 0
        screenWidth = 0
        radius = 0
        outcome = SpineblankOutcome(KEY_READY, "", SpineblankStage.Ready)
        reason = ""
        return SpineblankResult(state(), SpineblankMark.OK, "")
    }
}
