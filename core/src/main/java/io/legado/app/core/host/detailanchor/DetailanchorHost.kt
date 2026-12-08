package io.legado.app.core.host.detailanchor

/**
 * 锚点定位迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - ① position 恒在 [0, 1000]，整数除法不出现浮点误差。
 * - ② 多章节：position = (章节号-1) × 1000 / (章节总数-1)；单章节固定 0。
 * - ③ chapterIndex 为命中章节下标，0 起；无定位时为 -1。
 * - ④ 章节号大于总数钳到末章，计 clamped 并进 Degraded。
 * - ⑤ 章节号小于 1 视为非法输入，事件挡回。
 * - ⑥ 四态 Ready / Degraded / Empty / Failed 封闭。
 *
 * Host 不持有可变 UI 类型；定位为纯整数运算，不依赖随机源。
 */
class DetailanchorHost {

    /** 当前锚点快照（不可变，外部只读）；变更只能经 dispatch 写入，避免快照被旁路改乱。 */
    var state: AnchorSnapshot = AnchorSnapshot(
        chapterCount = 0,
        chapterNo = 0,
        chapterIndex = -1,
        position = 0,
    )
        private set

    /** 宿主显式四态：Ready/Degraded/Empty/Failed 落位固定，渲染层按态取弱化提示，不反推快照字段。 */
    var stage: DetailanchorStage = DetailanchorStage.Empty
        private set

    /** 最近一次事件的处置标记；标记与阶段分开，便于壳层按事件类型单独打点而不依赖当前阶段。 */
    var lastMark: DetailanchorMark = DetailanchorMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: DetailanchorStats = DetailanchorStats.Empty
        private set

    /** 已登记章节总数。 */
    private var count: Int = 0

    /** 最近命中章节下标；无定位为 -1。 */
    private var chapterIndex: Int = -1

    /** 最近归一化位置。 */
    private var position: Int = 0

    /** 降级置位：出现过钳制即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: DetailanchorEvent): AnchorSnapshot {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is DetailanchorEvent.SetChapters -> onSetChapters(event.count)
            is DetailanchorEvent.Locate -> onLocate(event.chapterNo)
            is DetailanchorEvent.Reset -> onReset()
        }
    }

    private fun onSetChapters(rawCount: Int): AnchorSnapshot {
        if (stage is DetailanchorStage.Failed) {
            return reject()
        }
        if (rawCount < 0) {
            return reject()
        }
        count = rawCount
        chapterIndex = -1
        position = 0
        degraded = false
        lastMark = DetailanchorMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onLocate(chapterNo: Int): AnchorSnapshot {
        if (stage is DetailanchorStage.Failed) {
            return reject()
        }
        if (count == 0) {
            return reject()
        }
        if (chapterNo < 1) {
            return reject()
        }
        val clamped = chapterNo > count
        val adopted = chapterNo.coerceAtMost(count)
        chapterIndex = adopted - 1
        position = positionFor(adopted)
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = DetailanchorMark.CLAMPED
        } else {
            lastMark = DetailanchorMark.PLAIN
        }
        stats = stats.copy(
            successCount = stats.successCount + 1,
            locatedCount = stats.locatedCount + 1,
        )
        refreshStage()
        return publish()
    }

    private fun onReset(): AnchorSnapshot {
        count = 0
        chapterIndex = -1
        position = 0
        degraded = false
        stage = DetailanchorStage.Empty
        lastMark = DetailanchorMark.PLAIN
        return publish()
    }

    /** 归一化位置：单章节固定 0；多章节按章节号线性映射到 [0, 1000]（判据①②）。 */
    private fun positionFor(chapterNo: Int): Int {
        if (count <= 1) {
            return 0
        }
        val raw = (chapterNo - 1) * 1000 / (count - 1)
        return raw.coerceIn(0, 1000)
    }

    private fun refreshStage() {
        stage = when {
            count == 0 -> DetailanchorStage.Empty
            degraded -> DetailanchorStage.Degraded
            else -> DetailanchorStage.Ready
        }
    }

    private fun reject(): AnchorSnapshot {
        lastMark = DetailanchorMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): AnchorSnapshot {
        state = AnchorSnapshot(
            chapterCount = count,
            chapterNo = chapterIndex + 1,
            chapterIndex = chapterIndex,
            position = position,
        )
        return state
    }
}
