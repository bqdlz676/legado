package io.legado.app.core.host.silkblank

import io.legado.app.core.host.silkblank.BlankKind
import io.legado.app.core.host.silkblank.BlankQuery
import io.legado.app.core.host.silkblank.BlankState
import io.legado.app.core.host.silkblank.SilkBlankEvent
import io.legado.app.core.host.silkblank.SilkBlankMark
import io.legado.app.core.host.silkblank.SilkBlankStage
import io.legado.app.core.host.silkblank.SilkBlankStats

/**
 * 空态稽查状态机迁移器（纯 JVM 整数，可单测）。
 *
 * 迁移要点：
 * - ① 幅宽为 0 → [BlankKind.ZERO_WIDTH]，文案键 silk.blank.zero_width。
 * - ② 密度为 0 → [BlankKind.ZERO_DENSITY]，文案键 silk.blank.zero_density。
 * - ③ 幅长 ≤ 0 → [BlankKind.ILLEGAL_LENGTH]，文案键 silk.blank.illegal_length。
 * - ④ 命中空态落 Empty，文案键与建议键成对输出；参数齐备落 Ready。
 * - ⑤ 任一参数为负落 Failed；四态封闭收口，无 null 兜底。
 * - ⑥ 同一稽查多条件并存时，按幅宽 → 密度 → 幅长优先级取首个命中。
 *
 * Host 不取系统时钟；nowMs 由事件入参带入。
 */
class SilkBlankHost {

    private companion object {
        /** 幅宽为零文案键。 */
        const val KEY_ZERO_WIDTH = "silk.blank.zero_width"

        /** 密度为零文案键。 */
        const val KEY_ZERO_DENSITY = "silk.blank.zero_density"

        /** 幅长非法文案键。 */
        const val KEY_ILLEGAL_LENGTH = "silk.blank.illegal_length"

        /** 复核幅宽建议键。 */
        const val ADVICE_WIDTH = "silk.advice.recheck_width"

        /** 复核密度建议键。 */
        const val ADVICE_DENSITY = "silk.advice.recheck_density"

        /** 复核幅长建议键。 */
        const val ADVICE_LENGTH = "silk.advice.recheck_length"
    }

    /** 当前空态快照（不可变，外部只读）。 */
    var state: BlankState = BlankState(BlankKind.NONE, "", "", 0, 0, 0)
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: SilkBlankStage = SilkBlankStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: SilkBlankMark = SilkBlankMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: SilkBlankStats = SilkBlankStats.Empty
        private set

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: SilkBlankEvent): BlankState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is SilkBlankEvent.Inspect -> onInspect(event.query, event.nowMs)
            is SilkBlankEvent.Clear -> onClear(event.nowMs)
        }
    }

    private fun onInspect(raw: BlankQuery, nowMs: Long): BlankState {
        if (stage == SilkBlankStage.Failed) {
            return reject(nowMs)
        }
        if (raw.width < 0 || raw.density < 0 || raw.length < 0) {
            fail("坯料参数为负：width=${raw.width}, density=${raw.density}, length=${raw.length}", nowMs)
            return state
        }

        when {
            raw.width == 0 -> {
                state = BlankState(BlankKind.ZERO_WIDTH, KEY_ZERO_WIDTH, ADVICE_WIDTH, raw.width, raw.density, raw.length)
                stage = SilkBlankStage.Empty
                stats = stats.copy(zeroWidthCount = stats.zeroWidthCount + 1)
            }
            raw.density == 0 -> {
                state = BlankState(BlankKind.ZERO_DENSITY, KEY_ZERO_DENSITY, ADVICE_DENSITY, raw.width, raw.density, raw.length)
                stage = SilkBlankStage.Empty
                stats = stats.copy(zeroDensityCount = stats.zeroDensityCount + 1)
            }
            raw.length <= 0 -> {
                state = BlankState(BlankKind.ILLEGAL_LENGTH, KEY_ILLEGAL_LENGTH, ADVICE_LENGTH, raw.width, raw.density, raw.length)
                stage = SilkBlankStage.Empty
                stats = stats.copy(illegalLengthCount = stats.illegalLengthCount + 1)
            }
            else -> {
                state = BlankState(BlankKind.NONE, "", "", raw.width, raw.density, raw.length)
                stage = SilkBlankStage.Ready
            }
        }
        lastMark = SilkBlankMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1, lastEventMs = nowMs)
        return state
    }

    private fun onClear(nowMs: Long): BlankState {
        if (nowMs < 0) {
            reject(nowMs)
            return state
        }
        state = BlankState(BlankKind.NONE, "", "", 0, 0, 0)
        stage = SilkBlankStage.Empty
        reason = ""
        lastMark = SilkBlankMark.PLAIN
        stats = stats.copy(lastEventMs = nowMs)
        return state
    }

    private fun reject(nowMs: Long): BlankState {
        lastMark = SilkBlankMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1, lastEventMs = nowMs)
        return state
    }

    private fun fail(reasonText: String, nowMs: Long) {
        reason = reasonText
        stage = SilkBlankStage.Failed
        lastMark = SilkBlankMark.INVALID
        stats = stats.copy(invalidCount = stats.invalidCount + 1, lastEventMs = nowMs)
    }
}
