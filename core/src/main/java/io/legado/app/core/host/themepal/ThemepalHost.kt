package io.legado.app.core.host.themepal

/**
 * 主题五色位状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，缺项
 * 派生与色位校验收口在本类，接线侧只能发事件不能就地改状态；适用条件：不取
 * 系统时钟、不依赖平台类型，时间一律走 nowMs 入参）。
 *
 * 迁移要点（对应派单判据）：
 * - ① 纸色缺项：基色向白混合三级明度。
 * - ② 墨色缺项：基色向黑混合三级明度。
 * - ③ 金色缺项：基色加红减蓝得暖金。
 * - ④ 朱色缺项：基色提红、压绿蓝得朱膘。
 * - ⑤ 边线缺项：基色通道取均值得中性灰边线。
 * - ⑥ 四态 Ready（五席全给）/ Degraded（有缺项派生）/ Empty / Failed。
 */
class ThemepalHost {

    private companion object {

        /** 合法打包色值上界：0xFFFFFF。 */
        const val COLOR_MASK = 0xFFFFFF

        /** 缺项哨兵：-1 表示待派生。 */
        const val MISSING = -1

        /** 纸 / 墨派生的明度千分比。 */
        const val PAPER_INK_STEP = 300

        /** 金色暖度格数。 */
        const val GOLD_WARM = 40
    }

    /** 当前配色快照（不可变，外部只读）。 */
    var state: PalState = PalState(entries = emptyList(), paletted = 0)
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: PalStage = PalStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: PalMark = PalMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ThemepalStats = ThemepalStats.Empty
        private set

    /** 已接受的配色结果序列。 */
    private var entries: List<PalEntry> = emptyList()

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: PalEvent): PalState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is PalEvent.Pal -> onPal(event.base, event.paper, event.ink, event.gold, event.vermilion, event.edge, event.nowMs)
            is PalEvent.Reset -> onReset()
        }
    }

    private fun onPal(
        base: Int,
        paper: Int,
        ink: Int,
        gold: Int,
        vermilion: Int,
        edge: Int,
        nowMs: Long,
    ): PalState {
        if (stage == PalStage.Failed) {
            return reject("已处于 Failed 态，事件拒入")
        }
        if (nowMs < 0L) {
            stage = PalStage.Failed
            reason = "nowMs 为负，时刻顺序非法"
            lastMark = PalMark.REJECTED
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            return publish()
        }
        if (base < 0 || base > COLOR_MASK) {
            return reject("基色打包值越界，须落在 [0, 0xFFFFFF]")
        }
        if (!slotLegal(paper) || !slotLegal(ink) || !slotLegal(gold) || !slotLegal(vermilion) || !slotLegal(edge)) {
            return reject("已给色位打包值越界，缺项须用 -1 哨兵")
        }

        var derived = 0
        val outPaper = if (paper == MISSING) { derived++; derivePaper(base) } else paper
        val outInk = if (ink == MISSING) { derived++; deriveInk(base) } else ink
        val outGold = if (gold == MISSING) { derived++; deriveGold(base) } else gold
        val outVermilion = if (vermilion == MISSING) { derived++; deriveVermilion(base) } else vermilion
        val outEdge = if (edge == MISSING) { derived++; deriveEdge(base) } else edge

        val entry = PalEntry(
            paper = outPaper,
            ink = outInk,
            gold = outGold,
            vermilion = outVermilion,
            edge = outEdge,
            supplied = 5 - derived,
            derived = derived,
        )
        entries = entries + entry

        lastMark = if (derived > 0) PalMark.DERIVED_FILL else PalMark.PLAIN
        if (derived > 0) {
            stats = stats.copy(derivedFillCount = stats.derivedFillCount + 1)
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        stats = stats.copy(paletteCount = stats.paletteCount + 1)
        refreshStage(derived)
        return publish()
    }

    private fun onReset(): PalState {
        entries = emptyList()
        stage = PalStage.Empty
        reason = ""
        lastMark = PalMark.PLAIN
        return publish()
    }

    /** 纸色：基色向白混合 PAPER_INK_STEP 千分比。 */
    private fun derivePaper(base: Int): Int {
        val r = red(base) + (255 - red(base)) * PAPER_INK_STEP / 1000
        val g = green(base) + (255 - green(base)) * PAPER_INK_STEP / 1000
        val b = blue(base) + (255 - blue(base)) * PAPER_INK_STEP / 1000
        return pack(r, g, b)
    }

    /** 墨色：基色向黑混合 PAPER_INK_STEP 千分比。 */
    private fun deriveInk(base: Int): Int {
        val r = red(base) * (1000 - PAPER_INK_STEP) / 1000
        val g = green(base) * (1000 - PAPER_INK_STEP) / 1000
        val b = blue(base) * (1000 - PAPER_INK_STEP) / 1000
        return pack(r, g, b)
    }

    /** 金色：基色加红减蓝，通道钳回 [0, 255]。 */
    private fun deriveGold(base: Int): Int {
        val r = (red(base) + GOLD_WARM).coerceIn(0, 255)
        val g = green(base)
        val b = (blue(base) - GOLD_WARM).coerceIn(0, 255)
        return pack(r, g, b)
    }

    /** 朱色：提红、压绿蓝，通道钳回 [0, 255]。 */
    private fun deriveVermilion(base: Int): Int {
        val r = (red(base) + 120).coerceIn(0, 255)
        val g = green(base) / 2
        val b = blue(base) / 2
        return pack(r, g, b)
    }

    /** 边线：三通道取均值得中性灰。 */
    private fun deriveEdge(base: Int): Int {
        val avg = (red(base) + green(base) + blue(base)) / 3
        return pack(avg, avg, avg)
    }

    private fun slotLegal(slot: Int): Boolean = slot == MISSING || slot in 0..COLOR_MASK

    private fun red(packed: Int): Int = (packed ushr 16) and 0xFF

    private fun green(packed: Int): Int = (packed ushr 8) and 0xFF

    private fun blue(packed: Int): Int = packed and 0xFF

    private fun pack(r: Int, g: Int, b: Int): Int = (r shl 16) or (g shl 8) or b

    private fun refreshStage(derived: Int) {
        if (stage == PalStage.Failed) {
            return
        }
        stage = when {
            entries.isEmpty() -> PalStage.Empty
            derived > 0 -> PalStage.Degraded
            else -> PalStage.Ready
        }
    }

    private fun reject(message: String): PalState {
        reason = message
        lastMark = PalMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        refreshStage(0)
        return publish()
    }

    private fun publish(): PalState {
        state = PalState(entries = entries, paletted = entries.size)
        return state
    }
}
