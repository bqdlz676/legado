package io.legado.app.core.host.cliptrunc

/**
 * 截断只读累计统计：事件总数、放行、硬切降级、空正文、非法上限、补省略号次数、
 * 句末停点次数、逗号停点次数、硬切次数。
 *
 * @property events 进入状态机的事件总数。
 * @property ready 正常停点截断或整段保留的次数。
 * @property degraded 找不到停点、只能限额硬切的次数。
 * @property empty 正文为空的次数。
 * @property failed 上限字数为非正数的次数。
 * @property ellipsis 发生截断并补省略号的次数。
 * @property sentenceCut 停在句末标点后的次数。
 * @property commaCut 停在逗号后的次数。
 * @property hardCut 无标点可依、限额硬切的次数。
 */
data class CliptruncStats(
    val events: Long,
    val ready: Long,
    val degraded: Long,
    val empty: Long,
    val failed: Long,
    val ellipsis: Long,
    val sentenceCut: Long,
    val commaCut: Long,
    val hardCut: Long,
) {

    companion object {

        /** 空基线：九项计数全部归零。 */
        val Empty: CliptruncStats = CliptruncStats(0, 0, 0, 0, 0, 0, 0, 0, 0)
    }

    /** 冻结一帧只读上报；键名固定，观测层与测试按名取值。 */
    fun snapshot(): Map<String, Long> = mapOf(
        "events" to events,
        "ready" to ready,
        "degraded" to degraded,
        "empty" to empty,
        "failed" to failed,
        "ellipsis" to ellipsis,
        "sentenceCut" to sentenceCut,
        "commaCut" to commaCut,
        "hardCut" to hardCut,
    )
}

/** 可变累加器：判定点就地递增，[snapshot] 复制一份对外，外部改不动内部累计。 */
class CliptruncStatsRecorder {

    private var events = 0L
    private var ready = 0L
    private var degraded = 0L
    private var empty = 0L
    private var failed = 0L
    private var ellipsis = 0L
    private var sentenceCut = 0L
    private var commaCut = 0L
    private var hardCut = 0L

    /** 登记一次事件投递。 */
    fun recordEvent() {
        events++
    }

    /** 登记一次正常放行。 */
    fun recordReady() {
        ready++
    }

    /** 登记一次硬切降级。 */
    fun recordDegraded() {
        degraded++
    }

    /** 登记一次空正文。 */
    fun recordEmpty() {
        empty++
    }

    /** 登记一次非法上限。 */
    fun recordFailed() {
        failed++
    }

    /** 登记一次省略号补写。 */
    fun recordEllipsis() {
        ellipsis++
    }

    /** 登记一次句末停点。 */
    fun recordSentenceCut() {
        sentenceCut++
    }

    /** 登记一次逗号停点。 */
    fun recordCommaCut() {
        commaCut++
    }

    /** 登记一次硬切。 */
    fun recordHardCut() {
        hardCut++
    }

    /** 取当前计数只读快照。 */
    fun snapshot(): CliptruncStats =
        CliptruncStats(
            events,
            ready,
            degraded,
            empty,
            failed,
            ellipsis,
            sentenceCut,
            commaCut,
            hardCut,
        )
}
