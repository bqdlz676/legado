package io.legado.app.core.host.glyphfallback

/**
 * 字形槽位回退状态机迁移器（纯 JVM，纯整数码位裁决；事件进结论出）。
 *
 * 迁移要点（对应派单判据）：
 * - 码位先分档（汉字 / 拉丁 / 标点 / 生僻），再取该档注册家族（判据①）；
 * - 命中档即记录 码位 -> 家族，未注册档进入缺字列表（判据②）；
 * - 缺字列表去重且保持首次出现顺序（判据③）；
 * - 整库无规则时裁决全部判缺，进 Failed 并列出缺字码（判据④）；
 * - 家族名为空的注册请求判 Failed 且不写入（判据⑤）；
 * - 四态收口：Ready 全覆盖 / Degraded 部分缺字 / Empty 空裁决 / Failed 脏数据或全无覆盖（判据⑥）。
 *
 * 边界兜底：空序列、未知档都不崩；重复注册同档覆盖旧家族。
 */
class GlyphfallbackHost {

    var state: FallbackState = FallbackState.Empty
        private set

    var stage: GlyphfallbackStage = GlyphfallbackStage.Empty
        private set

    var reason: String = ""
        private set

    var lastMark: GlyphfallbackMark = GlyphfallbackMark.PLAIN
        private set

    var stats: GlyphfallbackStats = GlyphfallbackStats.Empty
        private set

    var lastOutcome: ResolveOutcome? = null
        private set

    private val table: MutableMap<GlyphSlot, SlotEntry> = mutableMapOf()

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: GlyphfallbackEvent): FallbackState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is GlyphfallbackEvent.Register -> onRegister(event.slot, event.family, event.ranges, event.nowMs)
            is GlyphfallbackEvent.Resolve -> onResolve(event.codePoints, event.nowMs)
            is GlyphfallbackEvent.Reset -> onReset()
        }
    }

    private fun onRegister(slot: GlyphSlot, family: String, ranges: List<IntRange>, nowMs: Long): FallbackState {
        if (family.isBlank()) {
            reason = "注册家族名为空：slot=$slot"
            stage = GlyphfallbackStage.Failed
            lastMark = GlyphfallbackMark.REJECTED
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            return publish(nowMs)
        }
        table[slot] = SlotEntry(slot, family, ranges)
        lastMark = GlyphfallbackMark.PLAIN
        stage = if (table.isEmpty()) GlyphfallbackStage.Empty else GlyphfallbackStage.Ready
        stats = stats.copy(registeredSlots = table.size)
        return publish(nowMs)
    }

    private fun onResolve(codePoints: List<Int>, nowMs: Long): FallbackState {
        if (codePoints.isEmpty()) {
            lastOutcome = ResolveOutcome(emptyMap(), emptyList(), allCovered = true)
            stage = GlyphfallbackStage.Empty
            lastMark = GlyphfallbackMark.EMPTY
            return publish(nowMs)
        }
        if (table.isEmpty()) {
            val missing = distinctOrdered(codePoints)
            lastOutcome = ResolveOutcome(emptyMap(), missing, allCovered = false)
            stage = GlyphfallbackStage.Failed
            lastMark = GlyphfallbackMark.MISS
            stats = stats.copy(missingCount = stats.missingCount + missing.size)
            return publish(nowMs)
        }
        val matched = mutableMapOf<Int, String>()
        val missing = mutableListOf<Int>()
        val seenMissing = mutableSetOf<Int>()
        var covered = 0
        for (codePoint in codePoints) {
            val slot = classify(codePoint)
            val entry = table[slot]
            if (entry != null) {
                matched[codePoint] = entry.family
                covered += 1
            } else {
                if (seenMissing.add(codePoint)) {
                    missing.add(codePoint)
                }
            }
        }
        val allCovered = missing.isEmpty()
        lastOutcome = ResolveOutcome(matched, missing, allCovered)
        when {
            allCovered -> {
                stage = GlyphfallbackStage.Ready
                lastMark = GlyphfallbackMark.PLAIN
            }
            matched.isEmpty() -> {
                stage = GlyphfallbackStage.Failed
                lastMark = GlyphfallbackMark.MISS
            }
            else -> {
                stage = GlyphfallbackStage.Degraded
                lastMark = GlyphfallbackMark.PARTIAL
            }
        }
        stats = stats.copy(
            coveredCount = stats.coveredCount + covered,
            missingCount = stats.missingCount + missing.size,
        )
        return publish(nowMs)
    }

    private fun onReset(): FallbackState {
        table.clear()
        lastOutcome = null
        reason = ""
        stage = GlyphfallbackStage.Empty
        lastMark = GlyphfallbackMark.PLAIN
        return publish(0L)
    }

    private fun distinctOrdered(codes: List<Int>): List<Int> {
        val out = mutableListOf<Int>()
        val seen = mutableSetOf<Int>()
        for (code in codes) {
            if (seen.add(code)) {
                out.add(code)
            }
        }
        return out
    }

    private fun publish(nowMs: Long): FallbackState {
        state = FallbackState(table.values.toList(), nowMs)
        return state
    }

    companion object {

        /** 码位分档：汉字 / 拉丁 / 标点 / 生僻。 */
        fun classify(codePoint: Int): GlyphSlot = when {
            codePoint in 0x4e00..0x9fff ||
                codePoint in 0x3400..0x4dbf ||
                codePoint in 0xf900..0xfaff -> GlyphSlot.Han
            codePoint in 0x0030..0x0039 ||
                codePoint in 0x0041..0x005a ||
                codePoint in 0x0061..0x007a -> GlyphSlot.Latin
            codePoint in 0x3000..0x303f ||
                codePoint in 0xff00..0xffef ||
                codePoint in 0x2000..0x206f -> GlyphSlot.Punct
            else -> GlyphSlot.Rare
        }
    }
}
