package io.legado.app.core.a2.sheet2

/**
 * 半屏面板统计快照（只读不可变，纯 JVM）。
 *
 * 为什么与测量 / 吸附分件：单次回执是即时结论，统计是跨多次面板开合的累计回显
 * （量了几次、自然高度几次、触顶夹取几次、非法几次、累计余量多少）；累计内聚在
 * [Recorder]，出账拷成 [Snapshot]，外部拿不到可变状态。
 */
object SheetPanelStats {

    /**
     * 只读统计快照（不可变纯数据）。
     *
     * @param measuredCount 计入的测量次数。
     * @param assumedCount 自然高度未被夹取的次数。
     * @param clampedCount 被最大高度夹取的次数。
     * @param invalidCount 输入非法次数。
     * @param slackTotalPx 累计滚动余量（px）。
     */
    data class Snapshot(
        val measuredCount: Int,
        val assumedCount: Int,
        val clampedCount: Int,
        val invalidCount: Int,
        val slackTotalPx: Double,
    )

    /** 全零基线：空批次出账用，无记录时不猜均值、不猜余量。 */
    val EMPTY: Snapshot = Snapshot(0, 0, 0, 0, 0.0)

    /**
     * 累计记录器：逐条吃测量 / 余量 / 吸附回执，出账时拷成快照。
     *
     * 为什么不用全局单例：每次面板会话独立起止，多份记录互不串账；调用方需要几份
     * 独立累计就实例化几个记录器。
     */
    class Recorder {

        private var measured = 0
        private var assumed = 0
        private var clamped = 0
        private var invalid = 0
        private var slackTotal = 0.0

        /** 计入一条高度测量回执；三态分别归集，不混桶。 */
        fun record(outcome: PanelHeight.HeightOutcome) {
            measured += 1
            when (outcome) {
                is PanelHeight.HeightOutcome.Assumed -> {
                    assumed += 1
                    slackTotal += outcome.slackPx
                }
                is PanelHeight.HeightOutcome.Clamped -> clamped += 1
                is PanelHeight.HeightOutcome.Invalid -> invalid += 1
            }
        }

        /** 计入一条滚动余量回执；合法余量并入累计，非法只计坏输入桶。 */
        fun recordSlack(outcome: PanelHeight.SlackOutcome) {
            when (outcome) {
                is PanelHeight.SlackOutcome.Assumed -> slackTotal += outcome.slackPx
                is PanelHeight.SlackOutcome.Invalid -> invalid += 1
            }
        }

        /** 计入一条档位吸附回执；夹取与非法分别归集，成功命中并入 assumed 桶。 */
        fun recordSnap(outcome: TierSnap.SnapOutcome) {
            when (outcome) {
                is TierSnap.SnapOutcome.Assumed -> assumed += 1
                is TierSnap.SnapOutcome.Clamped -> clamped += 1
                is TierSnap.SnapOutcome.Invalid -> invalid += 1
            }
        }

        /** 测量批次是否有任何有效落点；空记录返回 false，供上层决定是否出账。 */
        fun hasValidEntry(): Boolean = assumed + clamped > 0

        /** 出只读快照；无记录时各桶归零，不补猜测值。 */
        fun snapshot(): Snapshot = Snapshot(
            measuredCount = measured,
            assumedCount = assumed,
            clampedCount = clamped,
            invalidCount = invalid,
            slackTotalPx = slackTotal,
        )
    }
}
