package io.legado.app.core.host.tabbar

/**
 * D25 底栏几何迁移器（纯 JVM 纯整数，可单测；不读系统钟、不做 IO、无协程、无浮点）。
 *
 * 判定口径：
 * - 可视宽、内边距、Tab 数、偏好高度为负，或左右内边距之和超出可视宽，落 Failed（INVALID）；
 * - D25 固定三 Tab，count 不等于 3 落 Failed，不做夹紧；
 * - 扣除安全区后布宽为零（含除零保护）落 Failed；
 * - 槽位均布：slot = 布宽 / count，余数并入末槽，末槽右界贴齐布宽右界，不留缝；
 * - 建议高度夹紧到 [HEIGHT_MIN, HEIGHT_MAX] 整数区间；nowMs 仅事件透传。
 */
class TabbarHost {

    private companion object {
        const val FIXED_COUNT = 3
        const val HEIGHT_MIN = 48
        const val HEIGHT_MAX = 56
        const val MAX_WIDTH = 100_000
    }

    /** 当前几何结论快照（不可变，外部只读）。 */
    var state: TabbarGeometry = TabbarGeometry(
        width = 0,
        insetLeft = 0,
        insetRight = 0,
        count = 0,
        heightSuggest = 0,
        slots = emptyList(),
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: TabbarStage = TabbarStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串，无 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: TabbarMark = TabbarMark.INVALID
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: TabbarStats = TabbarStats.Empty
        private set

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: TabbarEvent): TabbarGeometry {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is TabbarEvent.Inspect -> onInspect(event)
            TabbarEvent.Reset -> onReset()
        }
    }

    private fun onInspect(e: TabbarEvent.Inspect): TabbarGeometry {
        if (stage is TabbarStage.Failed) {
            reject()
            return state
        }
        if (e.width < 0 || e.width > MAX_WIDTH) {
            fail("可视宽非法：width=${e.width}")
            return state
        }
        if (e.insetLeft < 0 || e.insetRight < 0) {
            fail("安全区内边距为负：left=${e.insetLeft}, right=${e.insetRight}")
            return state
        }
        if (e.insetLeft + e.insetRight > e.width) {
            fail("内边距之和超出可视宽：left=${e.insetLeft}, right=${e.insetRight}, width=${e.width}")
            return state
        }
        if (e.count < 0) {
            fail("Tab 数为负：count=${e.count}")
            return state
        }
        if (e.count != FIXED_COUNT) {
            fail("D25 固定三 Tab，收到 count=${e.count}")
            return state
        }
        if (e.preferredHeight < 0) {
            fail("偏好高度为负：preferredHeight=${e.preferredHeight}")
            return state
        }
        val available = e.width - e.insetLeft - e.insetRight
        if (available <= 0) {
            fail("扣除安全区后布宽为零：available=$available")
            return state
        }
        val slot = available / e.count
        val slots = buildSlots(e.insetLeft, e.count, slot, available)
        val geometry = TabbarGeometry(
            width = e.width,
            insetLeft = e.insetLeft,
            insetRight = e.insetRight,
            count = e.count,
            heightSuggest = clampHeight(e.preferredHeight),
            slots = slots,
        )
        state = geometry
        stage = TabbarStage.Ready
        lastMark = TabbarMark.GEOMETRY_READY
        reason = ""
        stats = stats.copy(readyCount = stats.readyCount + 1)
        return geometry
    }

    // 余数并入末槽：末槽起界仍按 slot 推算，右界贴齐布宽右界，宽度 = slot + remainder。
    private fun buildSlots(
        insetLeft: Int,
        count: Int,
        slot: Int,
        available: Int,
    ): List<TabSlot> {
        val out = ArrayList<TabSlot>(count)
        for (i in 0 until count) {
            val start = insetLeft + i * slot
            val end = if (i == count - 1) {
                insetLeft + available
            } else {
                insetLeft + (i + 1) * slot
            }
            val center = (start + end) / 2
            out.add(TabSlot(index = i, startX = start, endX = end, centerX = center))
        }
        return out
    }

    private fun clampHeight(raw: Int): Int {
        if (raw < HEIGHT_MIN) return HEIGHT_MIN
        if (raw > HEIGHT_MAX) return HEIGHT_MAX
        return raw
    }

    private fun onReset(): TabbarGeometry {
        state = TabbarGeometry(
            width = 0,
            insetLeft = 0,
            insetRight = 0,
            count = 0,
            heightSuggest = 0,
            slots = emptyList(),
        )
        stage = TabbarStage.Empty
        reason = ""
        lastMark = TabbarMark.INVALID
        return state
    }

    private fun reject() {
        lastMark = TabbarMark.INVALID
        stats = stats.copy(
            rejectedCount = stats.rejectedCount + 1,
            invalidCount = stats.invalidCount + 1,
        )
    }

    private fun fail(reason: String) {
        this.reason = reason
        stage = TabbarStage.Failed
        lastMark = TabbarMark.INVALID
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }
}
