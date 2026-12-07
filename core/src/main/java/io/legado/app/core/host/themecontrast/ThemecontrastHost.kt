package io.legado.app.core.host.themecontrast

/**
 * 墨金可读性状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，定点
 * 相对亮度、对比比与方向建议收口在本类，接线侧只能发事件不能就地改状态；适用
 * 条件：不取系统时钟、不依赖平台类型，时间一律走 nowMs 入参，全程无浮点）。
 *
 * 迁移要点（对应派单判据）：
 * - ① 相对亮度按加权通道折算成千分比：(2126R+7152G+722B)/2550。
 * - ② 对比比放大百倍：100*(亮者亮度+50)/(暗者亮度+50)，封顶 2100。
 * - ③ 达到门槛记 passes，未达标给出提亮 / 加深建议。
 * - ④ 门槛越界钳回 [100, 2100]，记 thresholdClamped。
 * - ⑤ 亮于背景的未达标前景建议加深，暗于背景的建议提亮。
 * - ⑥ 四态 Ready / Degraded（门槛钳制过）/ Empty（尚无评估）/ Failed。
 */
class ThemecontrastHost {

    private companion object {

        /** 合法打包色值上界：0xFFFFFF。 */
        const val COLOR_MASK = 0xFFFFFF

        /** 对比比百倍值下界（1.00:1）。 */
        const val RATIO_MIN_100 = 100

        /** 对比比百倍值上界（21.00:1）。 */
        const val RATIO_MAX_100 = 2100
    }

    /** 当前评估快照（不可变，外部只读）。 */
    var state: TcState = TcState(entries = emptyList(), evaluated = 0)
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: TcStage = TcStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: TcMark = TcMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ThemecontrastStats = ThemecontrastStats.Empty
        private set

    /** 已接受的评估结果序列。 */
    private var entries: List<TcEntry> = emptyList()

    /** 降级置位：门槛钳制过即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: TcEvent): TcState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is TcEvent.Contrast -> onContrast(event.fg, event.bg, event.threshold, event.nowMs)
            is TcEvent.Reset -> onReset()
        }
    }

    private fun onContrast(fg: Int, bg: Int, threshold: Int, nowMs: Long): TcState {
        if (stage == TcStage.Failed) {
            return reject("已处于 Failed 态，事件拒入")
        }
        if (nowMs < 0L) {
            stage = TcStage.Failed
            reason = "nowMs 为负，时刻顺序非法"
            lastMark = TcMark.REJECTED
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            return publish()
        }
        if (fg < 0 || fg > COLOR_MASK || bg < 0 || bg > COLOR_MASK) {
            return reject("打包色值越界，须落在 [0, 0xFFFFFF]")
        }

        val thresholdClamped = threshold < RATIO_MIN_100 || threshold > RATIO_MAX_100
        val safeThreshold = threshold.coerceIn(RATIO_MIN_100, RATIO_MAX_100)

        val fgLuma = luminance(fg)
        val bgLuma = luminance(bg)
        val light = maxOf(fgLuma, bgLuma)
        val dark = minOf(fgLuma, bgLuma)
        val ratio100 = (100 * (light + 50) / (dark + 50)).coerceIn(0, RATIO_MAX_100)
        val passes = ratio100 >= safeThreshold
        val suggestion = when {
            passes -> TcSuggestion.NONE
            fgLuma < bgLuma -> TcSuggestion.LIGHTEN_FG
            fgLuma > bgLuma -> TcSuggestion.DEEPEN_FG
            else -> TcSuggestion.NONE
        }

        val entry = TcEntry(
            ratio100 = ratio100,
            passes = passes,
            suggestion = suggestion,
            fgLuma = fgLuma,
            bgLuma = bgLuma,
        )
        entries = entries + entry

        if (thresholdClamped) {
            degraded = true
            stats = stats.copy(thresholdClampedCount = stats.thresholdClampedCount + 1)
        }
        lastMark = if (thresholdClamped) TcMark.THRESHOLD_CLAMPED else TcMark.PLAIN
        stats = if (passes) {
            stats.copy(passCount = stats.passCount + 1)
        } else {
            stats.copy(failCount = stats.failCount + 1)
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): TcState {
        entries = emptyList()
        degraded = false
        stage = TcStage.Empty
        reason = ""
        lastMark = TcMark.PLAIN
        return publish()
    }

    /** 加权相对亮度千分比：(2126R+7152G+722B)/2550，定点整除。 */
    private fun luminance(packed: Int): Int {
        val r = red(packed)
        val g = green(packed)
        val b = blue(packed)
        return (2126 * r + 7152 * g + 722 * b) / 2550
    }

    private fun red(packed: Int): Int = (packed ushr 16) and 0xFF

    private fun green(packed: Int): Int = (packed ushr 8) and 0xFF

    private fun blue(packed: Int): Int = packed and 0xFF

    private fun refreshStage() {
        if (stage == TcStage.Failed) {
            return
        }
        stage = when {
            entries.isEmpty() -> TcStage.Empty
            degraded -> TcStage.Degraded
            else -> TcStage.Ready
        }
    }

    private fun reject(message: String): TcState {
        reason = message
        lastMark = TcMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        refreshStage()
        return publish()
    }

    private fun publish(): TcState {
        state = TcState(entries = entries, evaluated = entries.size)
        return state
    }
}
