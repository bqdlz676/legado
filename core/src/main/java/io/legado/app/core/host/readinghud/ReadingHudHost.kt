package io.legado.app.core.host.readinghud

import io.legado.app.core.host.readinghud.HudEvent
import io.legado.app.core.host.readinghud.HudInfo
import io.legado.app.core.host.readinghud.HudMark
import io.legado.app.core.host.readinghud.HudStage
import io.legado.app.core.host.readinghud.HudState
import io.legado.app.core.host.readinghud.ReadingHudStats

/**
 * 阅读页 HUD 状态机迁移器（纯 JVM，可单测）。
 * 为什么这样做：事件进、快照出，页码 / 电量钳制、样式回落与低电量常显收口在本类，
 * 接线侧只能发事件不能就地改快照；适用条件：时钟文案由外部注入，Host 不取系统时钟、不碰平台类型。
 *
 * 迁移要点（对应派单 §2 判据）：
 * - 页码钳到 [1, totalPages]；totalPages ≤0 进 Empty；页码越界记 clamped；
 * - percent 按 page/totalPages 截断到两位小数；
 * - 电量钳到 [0, 100]，≤15 自动切 LOW_BATTERY 记 autoLow；
 * - 样式只接受 MINIMAL / FULL / LOW_BATTERY，其余回落 MINIMAL 记 invalid；
 * - LOW_BATTERY 态 Toggle 被忽略，HUD 保持常显；
 * - 三态 Ready / Degraded(有 clamped/autoLow/invalid) / Empty(尚无被接受事件) / Failed。
 */
class ReadingHudHost {

    /** 当前 HUD 快照（不可变，外部只读）。 */
    var state: HudState = HudState(
        info = HudInfo(page = 0, totalPages = 0, percent = 0f, clockText = "", battery = 0),
        visible = true,
        style = STYLE_MINIMAL,
    )
        private set

    /** 宿主显式三态。 */
    var stage: HudStage = HudStage.Empty
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: HudMark = HudMark.PLAIN
        private set

    /** 最近一次可读提示码（无则 null）。 */
    var lastHint: String? = null
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingHudStats = ReadingHudStats.Empty
        private set

    /** 是否已有被接受落定的事件；Empty 以「尚未交互」为口径，而非目录读数是否为零。 */
    private var interacted: Boolean = false

    /** 是否曾出现钳制 / 自动低电 / 非法样式：Degraded 靠这个标志判。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: HudEvent): HudState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is HudEvent.Update -> onUpdate(event.page, event.totalPages)
            is HudEvent.Clock -> onClock(event.text)
            is HudEvent.Battery -> onBattery(event.pct)
            HudEvent.Toggle -> onToggle()
            is HudEvent.SetStyle -> onSetStyle(event.s)
            HudEvent.Reset -> onReset()
        }
    }

    private fun onUpdate(page: Int, totalPages: Int): HudState {
        if (totalPages <= 0) {
            state = state.copy(
                info = state.info.copy(page = 0, totalPages = 0, percent = 0f)
            )
            stage = HudStage.Empty
            lastMark = HudMark.EMPTY
            lastHint = "EMPTY_TOTAL"
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            return state
        }
        interacted = true
        val clampedPage = page.coerceIn(1, totalPages)
        val wasClamped = clampedPage != page
        val percent = ((clampedPage.toFloat() / totalPages.toFloat()) * 100f).toInt() / 100.0f
        state = state.copy(
            info = state.info.copy(
                page = clampedPage,
                totalPages = totalPages,
                percent = percent,
            )
        )
        if (wasClamped) {
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            degraded = true
            lastMark = HudMark.CLAMPED
            lastHint = "PAGE"
        } else {
            lastMark = HudMark.PLAIN
            lastHint = null
            stats = stats.copy(successCount = stats.successCount + 1)
        }
        recomputeStage()
        return state
    }

    private fun onClock(text: String): HudState {
        interacted = true
        state = state.copy(info = state.info.copy(clockText = text))
        lastMark = HudMark.PLAIN
        lastHint = null
        return state
    }

    private fun onBattery(pct: Int): HudState {
        interacted = true
        val effective = pct.coerceIn(MIN_BATTERY, MAX_BATTERY)
        val wasClamped = effective != pct
        state = state.copy(info = state.info.copy(battery = effective))
        if (effective <= LOW_BATTERY_THRESHOLD) {
            state = state.copy(style = STYLE_LOW_BATTERY)
            stats = stats.copy(autoLowCount = stats.autoLowCount + 1)
            degraded = true
            lastMark = HudMark.AUTO_LOW
            lastHint = "AUTO_LOW"
        } else if (wasClamped) {
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            degraded = true
            lastMark = HudMark.CLAMPED
            lastHint = "BATTERY"
        } else {
            lastMark = HudMark.PLAIN
            lastHint = null
            stats = stats.copy(successCount = stats.successCount + 1)
        }
        recomputeStage()
        return state
    }

    private fun onToggle(): HudState {
        // 省电优先：低电量态 HUD 常显，显隐切换一律忽略。
        if (state.style == STYLE_LOW_BATTERY) {
            lastMark = HudMark.IGNORED
            lastHint = "LOW_BATTERY"
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            return state
        }
        interacted = true
        state = state.copy(visible = !state.visible)
        lastMark = HudMark.PLAIN
        lastHint = null
        return state
    }

    private fun onSetStyle(s: String): HudState {
        interacted = true
        if (s in ALLOWED_STYLES) {
            state = state.copy(style = s)
            lastMark = HudMark.PLAIN
            lastHint = null
            stats = stats.copy(successCount = stats.successCount + 1)
        } else {
            state = state.copy(style = STYLE_MINIMAL)
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            degraded = true
            lastMark = HudMark.INVALID
            lastHint = "STYLE"
        }
        recomputeStage()
        return state
    }

    private fun onReset(): HudState {
        state = HudState(
            info = HudInfo(page = 0, totalPages = 0, percent = 0f, clockText = "", battery = 0),
            visible = true,
            style = STYLE_MINIMAL,
        )
        interacted = false
        degraded = false
        stage = HudStage.Empty
        lastMark = HudMark.PLAIN
        lastHint = null
        return state
    }

    private fun recomputeStage() {
        // Empty 只表示尚无被接受事件；已交互后出现 clamped/autoLow/invalid 即落 Degraded，
        // 空态判定不得抢占降级判定。
        stage = when {
            !interacted -> HudStage.Empty
            degraded -> HudStage.Degraded
            else -> HudStage.Ready
        }
    }

    companion object {
        /** 样式：极简。 */
        const val STYLE_MINIMAL: String = "MINIMAL"

        /** 样式：完整。 */
        const val STYLE_FULL: String = "FULL"

        /** 样式：低电量常显。 */
        const val STYLE_LOW_BATTERY: String = "LOW_BATTERY"

        /** 允许的样式封闭集合。 */
        private val ALLOWED_STYLES: Set<String> = setOf(STYLE_MINIMAL, STYLE_FULL, STYLE_LOW_BATTERY)

        /** 电量下限。 */
        const val MIN_BATTERY: Int = 0

        /** 电量上限。 */
        const val MAX_BATTERY: Int = 100

        /** 低电量阈值：≤ 该值自动切 LOW_BATTERY。 */
        const val LOW_BATTERY_THRESHOLD: Int = 15
    }
}
