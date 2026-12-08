package io.legado.app.core.host.starcount

/**
 * 排布宿主（纯 JVM 整数版心参数，不做渲染；为什么这样做：事件进、快照出，版心宽 /
 * 星径 / 行数的钳位与容星数、错位规则收口在本类，接线侧只能发事件不能就地改状态；
 * 适用条件：不依赖系统时钟、不取随机、不碰平台类型，时间一律由调用方入参）。
 *
 * 迁移要点（对应派单判据）：
 * - ① 版心宽 pageWidth 钳到 [PAGE_MIN, PAGE_MAX]，越界计 clamped。
 * - ② 星径 starDiameter 钳到 [DIAM_MIN, DIAM_MAX]，越界计 clamped。
 * - ③ 行数 rows 钳到 [ROW_MIN, ROW_MAX]，越界计 clamped；任一负值落 Failed。
 * - ④ 每行容星数 perRow = pageWidth / starDiameter（整除，星径钳位后至少 4，不除零）。
 * - ⑤ 总星数 totalStars = perRow × rows；每行容星数 ≤ 3 标记需隔行错位。
 * - ⑥ 四态 Ready / Degraded / Empty / Failed。
 */
class StarcountHost {

    private companion object {
        /** 版心宽下限（判据①）。 */
        const val PAGE_MIN = 32

        /** 版心宽上限（判据①）。 */
        const val PAGE_MAX = 4096

        /** 星径下限（判据②）。 */
        const val DIAM_MIN = 4

        /** 星径上限（判据②）。 */
        const val DIAM_MAX = 256

        /** 行数下限（判据③）。 */
        const val ROW_MIN = 1

        /** 行数上限（判据③）。 */
        const val ROW_MAX = 128

        /** 错位阈值：每行容星数不超过该值即需隔行错位（判据⑤）。 */
        const val STAGGER_LIMIT = 3
    }

    /** 当前排布快照（不可变，外部只读）。 */
    var state: CountState = CountState(
        spec = CountSpec(pageWidth = 0, starDiameter = 0, rows = 0),
        slots = emptyList(),
        perRow = 0,
        totalStars = 0,
        staggerNeeded = false,
        clamped = false,
        idempotent = false,
        lastMs = 0L,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: StarcountStage = StarcountStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串，不用 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: StarcountMark = StarcountMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: StarcountStats = StarcountStats.Empty
        private set

    /** 是否已提交过排布；未提交落 Empty。 */
    private var hasCount: Boolean = false

    /** 降级置位：发生过 clamped 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 上一条原始输入；用于判据幂等比对。 */
    private var hasLast: Boolean = false
    private var lastPage: Int = 0
    private var lastDiam: Int = 0
    private var lastRows: Int = 0

    /** 当前钳位后规格与逐行表。 */
    private var safeSpec: CountSpec = CountSpec(pageWidth = 0, starDiameter = 0, rows = 0)
    private var slots: List<CountSlot> = emptyList()
    private var safePerRow: Int = 0
    private var safeTotal: Int = 0
    private var safeStagger: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: StarcountEvent): CountState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is StarcountEvent.SetCount -> onSetCount(event.pageWidth, event.starDiameter, event.rows, event.nowMs)
            StarcountEvent.Reset -> onReset()
        }
    }

    private fun onSetCount(pageWidth: Int, starDiameter: Int, rows: Int, nowMs: Long): CountState {
        if (stage == StarcountStage.Failed) {
            return reject()
        }
        if (pageWidth < 0 || starDiameter < 0 || rows < 0) {
            return fail("版心宽 / 星径 / 行数为负：page=$pageWidth diam=$starDiameter rows=$rows")
        }

        val pageClamped = pageWidth < PAGE_MIN || pageWidth > PAGE_MAX
        val diamClamped = starDiameter < DIAM_MIN || starDiameter > DIAM_MAX
        val rowsClamped = rows < ROW_MIN || rows > ROW_MAX
        val clamped = pageClamped || diamClamped || rowsClamped

        val safePage = pageWidth.coerceIn(PAGE_MIN, PAGE_MAX)
        val safeDiam = starDiameter.coerceIn(DIAM_MIN, DIAM_MAX)
        val safeRows = rows.coerceIn(ROW_MIN, ROW_MAX)

        val idempotent = hasLast && lastPage == pageWidth && lastDiam == starDiameter && lastRows == rows
        hasLast = true
        lastPage = pageWidth
        lastDiam = starDiameter
        lastRows = rows

        safePerRow = safePage / safeDiam
        safeTotal = safePerRow * safeRows
        safeStagger = safePerRow <= STAGGER_LIMIT
        safeSpec = CountSpec(pageWidth = safePage, starDiameter = safeDiam, rows = safeRows)
        slots = buildSlots(safeRows, safePerRow, safeStagger)
        hasCount = true
        degraded = degraded || clamped

        when {
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = StarcountMark.IDEMPOTENT
            }
            clamped -> {
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = StarcountMark.CLAMPED
            }
            else -> lastMark = StarcountMark.PLAIN
        }
        stats = stats.copy(
            successCount = stats.successCount + 1,
            slotTotal = stats.slotTotal + slots.size,
            starTotal = stats.starTotal + safeTotal,
        )
        refreshStage()
        return publish(clamped = clamped, idempotent = idempotent, nowMs = nowMs)
    }

    private fun onReset(): CountState {
        hasCount = false
        degraded = false
        hasLast = false
        slots = emptyList()
        safeSpec = CountSpec(pageWidth = 0, starDiameter = 0, rows = 0)
        safePerRow = 0
        safeTotal = 0
        safeStagger = false
        stage = StarcountStage.Empty
        reason = ""
        lastMark = StarcountMark.PLAIN
        return publish(clamped = false, idempotent = false, nowMs = state.lastMs)
    }

    /** 逐行生成排布记录：错位开启时偶数行偏移半个星径（判据⑤）。 */
    private fun buildSlots(rows: Int, perRow: Int, stagger: Boolean): List<CountSlot> {
        val out = ArrayList<CountSlot>(rows)
        for (r in 0 until rows) {
            val offset = stagger && r % 2 == 1
            out.add(CountSlot(rowIndex = r, starsInRow = perRow, halfOffset = offset))
        }
        return out
    }

    private fun refreshStage() {
        if (stage == StarcountStage.Failed) {
            return
        }
        stage = when {
            !hasCount -> StarcountStage.Empty
            degraded -> StarcountStage.Degraded
            else -> StarcountStage.Ready
        }
    }

    private fun reject(): CountState {
        lastMark = StarcountMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish(clamped = false, idempotent = false, nowMs = state.lastMs)
    }

    private fun fail(message: String): CountState {
        stage = StarcountStage.Failed
        reason = message
        lastMark = StarcountMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish(clamped = false, idempotent = false, nowMs = state.lastMs)
    }

    private fun publish(clamped: Boolean, idempotent: Boolean, nowMs: Long): CountState {
        state = CountState(
            spec = safeSpec,
            slots = slots,
            perRow = safePerRow,
            totalStars = safeTotal,
            staggerNeeded = safeStagger,
            clamped = clamped,
            idempotent = idempotent,
            lastMs = nowMs,
        )
        return state
    }
}
