package io.legado.app.core.host.sealcase

import io.legado.app.core.host.sealcase.SealcaseEvent
import io.legado.app.core.host.sealcase.SealcaseMark
import io.legado.app.core.host.sealcase.SealcaseStage
import io.legado.app.core.host.sealcase.SealcaseState
import io.legado.app.core.host.sealcase.SealSlot
import io.legado.app.core.host.sealcase.SealcaseStats

/**
 * 印匣抽屉状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - ① sealName 空白兜底为「无名章」，计 filled。
 * - ② sizeMm 钳到 [8, 40] mm，越界计 clamped。
 * - ③ 同一 index 重复保留先到者，计 deduped。
 * - ④ slots 超 8 枚只保留 sizeMm 最大的 8 枚，计 trimmed。
 * - ⑤ 匣内有印才允许 ToggleCase，空匣开合被拒计 rejected。
 * - ⑥ 四态 Ready / Degraded(filled/clamped/deduped/trimmed) / Empty(无印) / Failed。
 *
 * Host 不取系统时钟、不碰平台类型；非有限浮点输入进 Failed，快照内不产生 NaN。
 */
class SealcaseHost {

    private companion object {
        /** 印面尺寸下限 mm（判据②）。 */
        const val SIZE_MIN = 8f

        /** 印面尺寸上限 mm。 */
        const val SIZE_MAX = 40f

        /** 匣内隔层 / 印章上限（判据④）。 */
        const val MAX_SLOTS = 8

        /** 空白印章名兜底（判据①）。 */
        const val FALLBACK_NAME = "无名章"
    }

    /** 当前印匣快照（不可变，外部只读）。 */
    var state: SealcaseState = SealcaseState(
        slots = emptyList(),
        opened = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: SealcaseStage = SealcaseStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: SealcaseMark = SealcaseMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: SealcaseStats = SealcaseStats.Empty
        private set

    /** 当前归一化印章清单。 */
    private var slots: List<SealSlot> = emptyList()

    /** 匣盖是否展开。 */
    private var opened: Boolean = false

    /** 降级置位：发生过 filled / clamped / deduped / trimmed 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: SealcaseEvent): SealcaseState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is SealcaseEvent.DataReady -> onDataReady(event.list)
            is SealcaseEvent.ToggleCase -> onToggleCase()
            is SealcaseEvent.Reset -> onReset()
        }
    }

    private fun onDataReady(raw: List<SealSlot>): SealcaseState {
        if (stage == SealcaseStage.Failed) {
            return reject()
        }
        val normalized = mutableListOf<SealSlot>()
        var filled = 0
        var clamped = 0
        var deduped = 0
        for (slot in raw) {
            if (slot.sizeMm.isNaN() || slot.sizeMm.isInfinite()) {
                fail("印章尺寸含非有限浮点：$slot")
                return publish()
            }
            // 判据③：同隔层序号重复，保留先到者，后者跳过。
            if (normalized.any { it.index == slot.index }) {
                deduped += 1
                continue
            }
            // 判据①：空白名兜底；判据②：尺寸双向钳制。
            val name = if (slot.sealName.isBlank()) FALLBACK_NAME else slot.sealName
            if (name != slot.sealName) {
                filled += 1
            }
            val size = slot.sizeMm.coerceIn(SIZE_MIN, SIZE_MAX)
            if (size != slot.sizeMm) {
                clamped += 1
            }
            normalized.add(SealSlot(index = slot.index, sealName = name, sizeMm = size))
        }
        // 判据④：超 8 枚按尺寸降序截断，同尺寸保持先到者（稳定排序）。
        var trimmed = 0
        val kept = if (normalized.size > MAX_SLOTS) {
            trimmed = normalized.size - MAX_SLOTS
            normalized.sortedByDescending { it.sizeMm }.take(MAX_SLOTS)
        } else {
            normalized
        }
        slots = kept
        if (filled > 0) {
            degraded = true
            stats = stats.copy(filledCount = stats.filledCount + filled)
        }
        if (clamped > 0) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + clamped)
        }
        if (deduped > 0) {
            degraded = true
            stats = stats.copy(dedupedCount = stats.dedupedCount + deduped)
        }
        if (trimmed > 0) {
            degraded = true
            stats = stats.copy(trimmedCount = stats.trimmedCount + trimmed)
        }
        lastMark = when {
            trimmed > 0 -> SealcaseMark.TRIMMED
            deduped > 0 -> SealcaseMark.DEDUPED
            filled > 0 -> SealcaseMark.FILLED
            clamped > 0 -> SealcaseMark.CLAMPED
            else -> SealcaseMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onToggleCase(): SealcaseState {
        if (stage == SealcaseStage.Failed) {
            return reject()
        }
        // 判据⑤：空匣不允许开合，事件挡回。
        if (slots.isEmpty()) {
            return reject()
        }
        opened = !opened
        lastMark = SealcaseMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): SealcaseState {
        slots = emptyList()
        opened = false
        degraded = false
        stage = SealcaseStage.Empty
        reason = null
        lastMark = SealcaseMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == SealcaseStage.Failed) {
            return
        }
        stage = when {
            slots.isEmpty() -> SealcaseStage.Empty
            degraded -> SealcaseStage.Degraded
            else -> SealcaseStage.Ready
        }
    }

    private fun reject(): SealcaseState {
        lastMark = SealcaseMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = SealcaseStage.Failed
        lastMark = SealcaseMark.INVALID
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }

    private fun publish(): SealcaseState {
        val next = SealcaseState(
            slots = slots,
            opened = opened,
        )
        state = next
        return next
    }
}
