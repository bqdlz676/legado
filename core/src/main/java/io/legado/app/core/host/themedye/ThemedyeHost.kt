package io.legado.app.core.host.themedye

import kotlin.math.min

/**
 * 基色派生状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，浅化 /
 * 加深 / 暖度算术收口在本类，接线侧只能发事件不能就地改状态；适用条件：不取
 * 系统时钟、不依赖平台类型，时间一律走 nowMs 入参，亮度偏移全部定点整数）。
 *
 * 迁移要点（对应派单判据）：
 * - ① 浅化一级：通道向白混合一个 lightStep 千分比。
 * - ② 浅化二级：步长翻倍后封顶 1000，再向白混合。
 * - ③ 加深一级 / 二级：通道向黑混合对应步长。
 * - ④ 暖度偏移：正偏加红减蓝，负偏反向，通道钳回 [0, 255]。
 * - ⑤ 明度步长越界钳回 [0, 1000]，暖度越界钳回 [-64, 64]，记降级。
 * - ⑥ 四态 Ready / Degraded（偏移钳制过）/ Empty（尚无派生）/ Failed。
 */
class ThemedyeHost {

    private companion object {

        /** 合法打包色值上界：0xFFFFFF。 */
        const val COLOR_MASK = 0xFFFFFF

        /** 明度步长千分比上界。 */
        const val STEP_MAX = 1000

        /** 暖度偏移单通道格数上界。 */
        const val WARM_MAX = 64
    }

    /** 当前派生快照（不可变，外部只读）。 */
    var state: DyeState = DyeState(entries = emptyList(), derived = 0)
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: DyeStage = DyeStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: DyeMark = DyeMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ThemedyeStats = ThemedyeStats.Empty
        private set

    /** 已接受的派生结果序列。 */
    private var entries: List<DyeEntry> = emptyList()

    /** 降级置位：偏移钳制过即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: DyeEvent): DyeState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is DyeEvent.Dye -> onDye(event.base, event.lightStep, event.warmShift, event.nowMs)
            is DyeEvent.Reset -> onReset()
        }
    }

    private fun onDye(base: Int, lightStep: Int, warmShift: Int, nowMs: Long): DyeState {
        if (stage == DyeStage.Failed) {
            return reject("已处于 Failed 态，事件拒入")
        }
        if (nowMs < 0L) {
            stage = DyeStage.Failed
            reason = "nowMs 为负，时刻顺序非法"
            lastMark = DyeMark.REJECTED
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            return publish()
        }
        if (base < 0 || base > COLOR_MASK) {
            return reject("基色打包值越界，须落在 [0, 0xFFFFFF]")
        }

        val stepClamped = lightStep.coerceIn(0, STEP_MAX)
        val warmClamped = warmShift.coerceIn(-WARM_MAX, WARM_MAX)
        val clamped = stepClamped != lightStep || warmClamped != warmShift

        val r = red(base)
        val g = green(base)
        val b = blue(base)
        val stepTwo = min(stepClamped * 2, STEP_MAX)

        val entry = DyeEntry(
            base = base,
            lightOne = pack(blendWhite(r, stepClamped), blendWhite(g, stepClamped), blendWhite(b, stepClamped)),
            lightTwo = pack(blendWhite(r, stepTwo), blendWhite(g, stepTwo), blendWhite(b, stepTwo)),
            deepOne = pack(blendBlack(r, stepClamped), blendBlack(g, stepClamped), blendBlack(b, stepClamped)),
            deepTwo = pack(blendBlack(r, stepTwo), blendBlack(g, stepTwo), blendBlack(b, stepTwo)),
            warmed = pack(warmRed(r, warmClamped), g, warmBlue(b, warmClamped)),
            stepUsed = stepClamped,
            warmUsed = warmClamped,
        )
        entries = entries + entry

        if (clamped) {
            degraded = true
            lastMark = DyeMark.OFFSET_CLAMPED
            stats = stats.copy(offsetClampedCount = stats.offsetClampedCount + 1)
        } else {
            lastMark = DyeMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        stats = stats.copy(derivedCount = stats.derivedCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): DyeState {
        entries = emptyList()
        degraded = false
        stage = DyeStage.Empty
        reason = ""
        lastMark = DyeMark.PLAIN
        return publish()
    }

    /** 向白混合：ch + (255 - ch) * step / 1000，定点整除。 */
    private fun blendWhite(channel: Int, step: Int): Int {
        return channel + (255 - channel) * step / STEP_MAX
    }

    /** 向黑混合：ch * (1000 - step) / 1000，定点整除。 */
    private fun blendBlack(channel: Int, step: Int): Int {
        return channel * (STEP_MAX - step) / STEP_MAX
    }

    private fun warmRed(channel: Int, warm: Int): Int {
        return (channel + warm).coerceIn(0, 255)
    }

    private fun warmBlue(channel: Int, warm: Int): Int {
        return (channel - warm).coerceIn(0, 255)
    }

    private fun red(packed: Int): Int = (packed ushr 16) and 0xFF

    private fun green(packed: Int): Int = (packed ushr 8) and 0xFF

    private fun blue(packed: Int): Int = packed and 0xFF

    private fun pack(r: Int, g: Int, b: Int): Int = (r shl 16) or (g shl 8) or b

    private fun refreshStage() {
        if (stage == DyeStage.Failed) {
            return
        }
        stage = when {
            entries.isEmpty() -> DyeStage.Empty
            degraded -> DyeStage.Degraded
            else -> DyeStage.Ready
        }
    }

    private fun reject(message: String): DyeState {
        reason = message
        lastMark = DyeMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        refreshStage()
        return publish()
    }

    private fun publish(): DyeState {
        state = DyeState(entries = entries, derived = entries.size)
        return state
    }
}
