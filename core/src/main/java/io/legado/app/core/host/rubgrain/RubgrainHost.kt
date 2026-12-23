package io.legado.app.core.host.rubgrain

/**
 * 墨色浓淡测算状态机（纯 JVM；事件进结论出）。
 * 判据：① 凹凸度或压印力越出 0–1000 判 Failed ② 凹凸度为零判 Empty ③ 浓淡 = 凹凸度 x 压印力 / 1000
 * ④ 浓淡 > 850 判过浓 Degraded 并回推建议力 ⑤ 建议力按目标浓淡 700 反算并钳制在 0–1000（除法先判零）
 * ⑥ Ready/Degraded/Empty/Failed 四态封闭。
 */
class RubgrainHost {

    private companion object {
        const val SCALE = 1000
        const val HEAVY_LINE = 850
        const val TARGET_DENSITY = 700
    }

    var state: GrainResult = GrainResult(0, 0, 0, false, 0, GrainKind.Balanced, "", "", 0L)
        private set
    var stage: RubgrainStage = RubgrainStage.Ready
        private set
    var reason: String = ""
        private set
    var lastMark: GrainMark = GrainMark.OK
        private set
    var stats: RubgrainStats = RubgrainStats.Empty
        private set

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: RubgrainEvent): GrainResult {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is RubgrainEvent.Assess -> onAssess(event.grain, event.pressure, event.nowMs)
            is RubgrainEvent.Reset -> onReset()
        }
    }

    private fun onAssess(grain: Int, pressure: Int, nowMs: Long): GrainResult {
        if (stage == RubgrainStage.Failed) return reject()
        if (grain < 0 || grain > SCALE || pressure < 0 || pressure > SCALE) {
            fail("参数越界：grain=$grain pressure=$pressure（须落在 0–1000）")
            return publish(nowMs)
        }
        if (grain == 0) {
            publishFlat(pressure, nowMs)
            return state
        }
        val density = grain * pressure / SCALE
        val tooHeavy = density > HEAVY_LINE
        val suggested = if (tooHeavy) suggestPressure(grain) else pressure
        when {
            tooHeavy -> publishHeavy(grain, pressure, density, suggested, nowMs)
            else -> publishBalanced(grain, pressure, density, suggested, nowMs)
        }
        return state
    }

    private fun suggestPressure(grain: Int): Int {
        if (grain == 0) return 0
        val raw = TARGET_DENSITY * SCALE / grain
        return when {
            raw > SCALE -> SCALE
            raw < 0 -> 0
            else -> raw
        }
    }

    private fun publishBalanced(
        grain: Int,
        pressure: Int,
        density: Int,
        suggestedPressure: Int,
        nowMs: Long,
    ) {
        state = GrainResult(
            grain,
            pressure,
            density,
            false,
            suggestedPressure,
            GrainKind.Balanced,
            "",
            "墨色浓淡适中，可继续逐行拓印",
            nowMs,
        )
        lastMark = GrainMark.OK
        stage = RubgrainStage.Ready
        stats = stats.copy(readyCount = stats.readyCount + 1)
    }

    private fun publishHeavy(
        grain: Int,
        pressure: Int,
        density: Int,
        suggestedPressure: Int,
        nowMs: Long,
    ) {
        state = GrainResult(
            grain,
            pressure,
            density,
            true,
            suggestedPressure,
            GrainKind.Heavy,
            "grain.degraded.heavy",
            "墨色过浓：建议减轻压印力，避免字口洇墨糊底",
            nowMs,
        )
        lastMark = GrainMark.HEAVY
        stage = RubgrainStage.Degraded
        stats = stats.copy(degradedCount = stats.degradedCount + 1)
    }

    private fun publishFlat(pressure: Int, nowMs: Long) {
        state = GrainResult(
            0,
            pressure,
            0,
            false,
            0,
            GrainKind.Flat,
            "grain.empty.flat",
            "纸面平坦无凹凸：请确认宣纸贴合碑面，或碑面字迹已显露",
            nowMs,
        )
        lastMark = GrainMark.FLAT
        stage = RubgrainStage.Empty
        stats = stats.copy(emptyCount = stats.emptyCount + 1)
    }

    private fun onReset(): GrainResult {
        reason = ""
        stage = RubgrainStage.Ready
        lastMark = GrainMark.OK
        state = GrainResult(0, 0, 0, false, 0, GrainKind.Balanced, "", "", 0L)
        return publish(0L)
    }

    private fun reject(): GrainResult {
        lastMark = GrainMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish(state.nowMs)
    }

    private fun fail(cause: String) {
        reason = cause
        stage = RubgrainStage.Failed
        lastMark = GrainMark.FAILED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publish(nowMs: Long): GrainResult {
        state = state.copy(nowMs = nowMs)
        return state
    }
}
