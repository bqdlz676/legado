package io.legado.app.audio.focus

/**
 * 专注模式闭环（AUDIO-FOCUS-01，纯 JVM 状态机）。
 *
 * 〔规格口径〕选场景 → 计时 → 结束确认 → 过短不记成绩并鼓励 → 第 N 次专注成就 → 分享卡；
 * 不强制登录、不强制分享；结束确认可取消继续；计时异常按已有分钟数结算。
 *
 * 〔状态链〕SELECTING → RUNNING ⇄ CONFIRMING → FINISHED；中途放弃 → ABANDONED。
 * 计时由壳层节拍驱动 [tick]，内核不读系统钟；结算口径只看已累计秒数。
 *
 * 〔记录端口〕历史专注次数经 [FocusRecordStore] 注入；成就阈值见 [MILESTONES]。
 * 无登录 / 无分享强制：分享卡只是结算产物，UI 可选择不展示。
 */
interface FocusRecordStore {
    /** 历史已计入成绩的专注次数。 */
    fun sessionCount(): Int
}

/** 专注场景。 */
data class FocusScenario(val id: String, val label: String)

/** 结算分享卡载荷；纯数据，UI 自行渲染。 */
data class FocusShareCard(
    val title: String,
    val scenarioLabel: String,
    val minutes: Int,
    val recorded: Boolean,
    val milestone: Int?,
)

/** 结算结果。 */
data class FocusSettlement(
    val recorded: Boolean,
    val minutes: Int,
    val encouragement: String?,
    val milestone: Int?,
    val shareCard: FocusShareCard,
)

enum class FocusPhase { SELECTING, RUNNING, CONFIRMING, FINISHED, ABANDONED }

class FocusSession(
    private val store: FocusRecordStore = InMemoryFocusStore(0),
) {

    var phase: FocusPhase = FocusPhase.SELECTING
        private set

    private var scenario: FocusScenario? = null
    private var elapsedSec: Int = 0
    private var targetMinutes: Int = 0

    /** 当前累计专注秒数（只读快照）。 */
    val elapsedSeconds: Int get() = elapsedSec

    /** 选择场景；仅 SELECTING 态可改。 */
    fun choose(scenario: FocusScenario): Boolean {
        if (phase != FocusPhase.SELECTING) return false
        this.scenario = scenario
        return true
    }

    /** 开始计时；必须先选场景。 */
    fun start(durationMinutes: Int): Boolean {
        if (scenario == null || phase != FocusPhase.SELECTING) return false
        targetMinutes = durationMinutes.coerceAtLeast(0)
        elapsedSec = 0
        phase = FocusPhase.RUNNING
        return true
    }

    /** 节拍推进；累计已专注秒数。 */
    fun tick(seconds: Int) {
        if (phase != FocusPhase.RUNNING) return
        elapsedSec += seconds.coerceAtLeast(0)
    }

    /** 请求结束，进入确认态；RUNNING 态可进入。 */
    fun requestEnd(): Boolean {
        if (phase != FocusPhase.RUNNING) return false
        phase = FocusPhase.CONFIRMING
        return true
    }

    /**
     * 结束确认。
     * @param confirmed true 结算；false 取消继续（回到 RUNNING，不结算）。
     * @return 结算结果；取消继续时返回 null。
     */
    fun end(confirmed: Boolean): FocusSettlement? {
        if (phase != FocusPhase.CONFIRMING) return null
        if (!confirmed) {
            phase = FocusPhase.RUNNING
            return null
        }
        phase = FocusPhase.FINISHED
        return settle()
    }

    /** 中途放弃：不计成绩，不出结算卡。 */
    fun abandon() {
        phase = FocusPhase.ABANDONED
    }

    private fun settle(): FocusSettlement {
        val minutes = elapsedSec / 60
        val scenarioLabel = scenario?.label ?: "专注"
        val recorded = elapsedSec >= MIN_RECORDED_SECONDS
        val nextCount = store.sessionCount() + 1
        val milestone = if (recorded && nextCount in MILESTONES) nextCount else null

        val encouragement = when {
            !recorded -> "这次专注时长较短，再坚持一小会儿就记入成绩啦"
            milestone != null -> "第 $milestone 次专注，又稳进一步"
            else -> "专注完成，继续保持"
        }

        val shareCard = FocusShareCard(
            title = "专注记录",
            scenarioLabel = scenarioLabel,
            minutes = minutes,
            recorded = recorded,
            milestone = milestone,
        )
        return FocusSettlement(
            recorded = recorded,
            minutes = minutes,
            encouragement = encouragement,
            milestone = milestone,
            shareCard = shareCard,
        )
    }

    companion object {
        /** 计入成绩的最短专注秒数；不足不记成绩但给鼓励。 */
        const val MIN_RECORDED_SECONDS: Int = 60

        /** 第 N 次成就阈值。 */
        val MILESTONES: List<Int> = listOf(1, 3, 7, 14, 30, 100)
    }

    /** 内存计数桩：测试 / 无持久化接线时使用。 */
    class InMemoryFocusStore(private val count: Int) : FocusRecordStore {
        override fun sessionCount(): Int = count
    }
}
