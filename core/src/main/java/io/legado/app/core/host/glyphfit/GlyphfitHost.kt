package io.legado.app.core.host.glyphfit

/**
 * 字宽预算与字号适配状态机迁移器（纯 JVM，纯整数算法；事件进结论出）。
 *
 * 迁移要点（对应派单判据）：
 * - 贪心装字：累加各字推进宽，装得下才计入 fitCount，余量 = 预算 − 已用宽度（判据①）；
 * - 整行装不下时按 预算×字号 / 整行总宽 折算缩减字号，钳位到 [MIN_SIZE, 基准字号]（判据②）；
 * - 最小字号下整行仍溢出判 Failed（判据③）；
 * - 预算或字号非正直接判 Failed，不参与装字（判据④）；
 * - 生僻码位按全角计宽并单独计数，供台账核对（判据⑤）；
 * - 四态收口：Ready 整行装下 / Degraded 部分装下或折算过字号 / Empty 空序列 / Failed 脏数据（判据⑥）。
 *
 * 边界兜底：空序列、未知区间都不崩；重复查询覆盖上一轮结论，累计统计只增不减。
 */
class GlyphfitHost {

    var state: FitState = FitState.Empty
        private set

    var stage: GlyphfitStage = GlyphfitStage.Empty
        private set

    var reason: String = ""
        private set

    var lastMark: GlyphfitMark = GlyphfitMark.PLAIN
        private set

    var stats: GlyphfitStats = GlyphfitStats.Empty
        private set

    private var lastResult: FitResult? = null

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: GlyphfitEvent): FitState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is GlyphfitEvent.Fit -> onFit(event.query)
            is GlyphfitEvent.Reset -> onReset()
        }
    }

    private fun onFit(query: FitQuery): FitState {
        if (query.budget <= 0 || query.fontSize <= 0) {
            fail("预算或字号非正：budget=${query.budget}, fontSize=${query.fontSize}")
            return publish(query.nowMs)
        }
        if (query.codePoints.isEmpty()) {
            lastResult = FitResult(
                fitCount = 0,
                usedWidth = 0,
                leftover = query.budget,
                degraded = false,
                reducedSize = query.fontSize,
                failed = false,
            )
            stage = GlyphfitStage.Empty
            lastMark = GlyphfitMark.EMPTY
            stats = stats.copy(
                packedBatches = stats.packedBatches + 1,
                emptyCount = stats.emptyCount + 1,
            )
            return publish(query.nowMs)
        }
        val rare = query.codePoints.count { classify(it) == GlyphfitClass.Rare }
        val totalWidth = query.codePoints.sumOf { advance(it, query.fontSize) }
        var running = 0
        var fitCount = 0
        for (codePoint in query.codePoints) {
            val w = advance(codePoint, query.fontSize)
            if (running + w <= query.budget) {
                running += w
                fitCount += 1
            } else {
                break
            }
        }
        val leftover = query.budget - running
        if (fitCount == query.codePoints.size) {
            lastResult = FitResult(
                fitCount = fitCount,
                usedWidth = running,
                leftover = leftover,
                degraded = false,
                reducedSize = query.fontSize,
                failed = false,
            )
            stage = GlyphfitStage.Ready
            lastMark = GlyphfitMark.PLAIN
            stats = stats.copy(
                packedBatches = stats.packedBatches + 1,
                rareGlyphs = stats.rareGlyphs + rare,
            )
            return publish(query.nowMs)
        }
        val reduced = reduceSize(query.budget, query.fontSize, totalWidth)
        val scaledTotal = if (query.fontSize > 0) totalWidth * reduced / query.fontSize else totalWidth
        if (scaledTotal > query.budget) {
            lastResult = FitResult(
                fitCount = fitCount,
                usedWidth = running,
                leftover = leftover,
                degraded = true,
                reducedSize = MIN_SIZE,
                failed = true,
            )
            fail("最小字号仍放不下整行：totalWidth=$totalWidth, budget=${query.budget}")
            stats = stats.copy(rareGlyphs = stats.rareGlyphs + rare)
            return publish(query.nowMs)
        }
        lastResult = FitResult(
            fitCount = fitCount,
            usedWidth = running,
            leftover = leftover,
            degraded = true,
            reducedSize = reduced,
            failed = false,
        )
        stage = GlyphfitStage.Degraded
        lastMark = if (reduced < query.fontSize) GlyphfitMark.REDUCED else GlyphfitMark.PARTIAL
        stats = stats.copy(
            packedBatches = stats.packedBatches + 1,
            degradedCount = stats.degradedCount + 1,
            rareGlyphs = stats.rareGlyphs + rare,
        )
        return publish(query.nowMs)
    }

    /** 按整数比例折算可容纳整行的字号，钳位到 [MIN_SIZE, 基准字号]。 */
    private fun reduceSize(budget: Int, fontSize: Int, totalWidth: Int): Int {
        if (totalWidth <= 0) return fontSize
        val ratio = budget * fontSize / totalWidth
        return ratio.coerceIn(MIN_SIZE, fontSize)
    }

    private fun onReset(): FitState {
        lastResult = null
        reason = ""
        stage = GlyphfitStage.Empty
        lastMark = GlyphfitMark.PLAIN
        return publish(0L)
    }

    private fun fail(cause: String) {
        reason = cause
        stage = GlyphfitStage.Failed
        lastMark = GlyphfitMark.FAILED
        stats = stats.copy(failedCount = stats.failedCount + 1)
    }

    private fun publish(nowMs: Long): FitState {
        state = FitState(lastResult, nowMs)
        return state
    }

    companion object {

        /** 码位分档：汉字 / 半角拉丁数字 / 生僻，其余按生僻处理。 */
        fun classify(codePoint: Int): GlyphfitClass = when {
            codePoint in 0x4e00..0x9fff ||
                codePoint in 0x3400..0x4dbf ||
                codePoint in 0xf900..0xfaff -> GlyphfitClass.Full
            codePoint in 0x0030..0x0039 ||
                codePoint in 0x0041..0x005a ||
                codePoint in 0x0061..0x007a -> GlyphfitClass.Half
            else -> GlyphfitClass.Rare
        }

        /** 单字推进宽：全角 / 生僻 = 字号；半角 = 字号 / 2（整数向下取整）。 */
        fun advance(codePoint: Int, fontSize: Int): Int {
            val cls = classify(codePoint)
            return if (cls == GlyphfitClass.Half) fontSize / 2 else fontSize
        }
    }
}
