package io.legado.app.core.host.jumpmark

/**
 * 进度书签宿主（纯 JVM，无 IO、无系统时钟、无协程、无随机）。
 *
 * 生成口径：
 * - 章节号必须 1 起；小于 1 按非法处理，进 Failed 态，不兜底成首章。
 * - 章内百分比钳位到 0..100；越界不拒收，落 Degraded 态并留痕 clamped。
 * - 稳定键由章节号与钳位后百分比纯整数派生，零填充保证字典序与章节序一致；
 *   可读位置文本另走展示口径，两条互不影响。
 */
class JumpmarkHost {

    private val recorder = JumpmarkStatsRecorder()

    private var initialized = false
    private var last: MarkState = MarkState(0, 0, "", "", "")
    private var lastMark: MarkMark = MarkMark.OK

    /**
     * 投递一个书签事件，返回只读快照。
     * 为什么事件分派收口在本方法：章节判定、百分比钳位与稳定键派生只随本入口推进，外部不就地拼稳定键，
     * 保证同一入参重复生成的键与文本一致，复位只回空态结论而累计台账不清零。
     */
    fun accept(event: MarkEvent): MarkState = when (event) {
        is MarkEvent.Generate -> generate(event.chapter, event.percent, event.nowMs)
        is MarkEvent.Reset -> onReset()
    }

    /** 按章节号与章内百分比生成书签。 */
    fun generate(chapter: Int, percent: Int, nowMs: Long): MarkState {
        recorder.recordGenerated(nowMs)
        if (chapter < MIN_CHAPTER) {
            recorder.recordInvalid()
            initialized = true
            lastMark = MarkMark.INVALID
            last = MarkState(
                chapter = chapter,
                percent = percent,
                stableKey = "",
                locationText = "",
                reason = "chapter invalid",
            )
            return last
        }
        val clampedPercent = percent.coerceIn(MIN_PERCENT, MAX_PERCENT)
        val clamped = clampedPercent != percent
        if (clamped) {
            recorder.recordClamped()
        }
        val stableKey = stableKeyOf(chapter, clampedPercent)
        val locationText = "第${chapter}章 · ${clampedPercent}%"
        initialized = true
        lastMark = if (clamped) MarkMark.CLAMPED else MarkMark.OK
        last = MarkState(
            chapter = chapter,
            percent = clampedPercent,
            stableKey = stableKey,
            locationText = locationText,
            reason = "",
        )
        return last
    }

    /** 当前书签只读快照。 */
    fun state(): MarkState = last

    /** 当前宿主显式状态。 */
    fun stage(): MarkStage = when {
        !initialized -> MarkStage.Empty
        lastMark == MarkMark.INVALID -> MarkStage.Failed
        lastMark == MarkMark.CLAMPED -> MarkStage.Degraded
        else -> MarkStage.Ready
    }

    /** 当前累计统计只读快照。 */
    fun stats(): JumpmarkStats = recorder.snapshot()

    private fun onReset(): MarkState {
        initialized = false
        lastMark = MarkMark.OK
        last = MarkState(0, 0, "", "", "")
        return last
    }

    private fun stableKeyOf(chapter: Int, percent: Int): String {
        val chapterPart = chapter.toString().padStart(CHAPTER_PAD, '0')
        val percentPart = percent.toString().padStart(PERCENT_PAD, '0')
        return "ch$chapterPart-p$percentPart"
    }

    private companion object {
        const val MIN_CHAPTER: Int = 1
        const val MIN_PERCENT: Int = 0
        const val MAX_PERCENT: Int = 100
        const val CHAPTER_PAD: Int = 4
        const val PERCENT_PAD: Int = 3
    }
}
