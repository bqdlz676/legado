package io.legado.app.core.host.volumetristate

import io.legado.app.core.host.volumetristate.VolumeEvent
import io.legado.app.core.host.volumetristate.VolumeMark
import io.legado.app.core.host.volumetristate.VolumeMode
import io.legado.app.core.host.volumetristate.VolumeStage
import io.legado.app.core.host.volumetristate.VolumeState

/**
 * 喇叭三态开关状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单 §4 判据）：
 * - 默认 [VolumeMode.FULL]；Toggle 顺时针循环 FULL → SFX_ONLY → MUTED → FULL，不可逆序跳；
 * - 增益硬约束：任何状态 bgmGain ≤ sfxGain；MUTED 两者皆 0；SFX_ONLY 时 bgmGain = 0；
 * - 用户音乐优先：userMusicActive = true 时 bgmGain 归 0；切模式不改写「用户音乐在响」
 *   这一事实，切回 FULL 也不得把 bgmGain 抬回去；
 * - SuppressBgm 期间 bgmGain = 0；Restore 仅在非 MUTED 且无用户音乐时恢复；
 * - 持久化纯数据 toPersist / fromPersist：非法或缺失值回落 fallback，mark = INVALID，
 *   不抛异常。
 */
class VolumeTriStateHost {

    /** 当前音量状态（不可变，外部只读）。 */
    var state: VolumeState = VolumeState(
        mode = VolumeMode.FULL,
        bgmGain = BGM_FULL,
        sfxGain = SFX_FULL,
        userMusicActive = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Failed。 */
    var stage: VolumeStage = VolumeStage.Ready
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: VolumeMark = VolumeMark.PLAIN
        private set

    /** 最近一次可读提示码（无则 null）。 */
    var lastHint: String? = null
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: VolumeTriStateStats = VolumeTriStateStats.Empty
        private set

    /** BGM 压制截止时间戳，由调用方传参；null 表示未压制。Host 不取系统时钟。 */
    private var suppressedUntilMs: Long? = null

    /** 事件入口。 */
    fun dispatch(event: VolumeEvent): VolumeState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            VolumeEvent.Toggle -> onToggle()
            is VolumeEvent.SetMode -> onSetMode(event.mode)
            is VolumeEvent.UserMusic -> onUserMusic(event.active)
            is VolumeEvent.SuppressBgm -> onSuppressBgm(event.untilMs)
            VolumeEvent.Restore -> onRestore()
        }
    }

    private fun onToggle(): VolumeState {
        val next = ORDER[(state.mode.ordinal + 1) % ORDER.size]
        applyMode(next)
        return state
    }

    private fun onSetMode(mode: VolumeMode): VolumeState {
        applyMode(mode)
        return state
    }

    private fun onUserMusic(active: Boolean): VolumeState {
        // 事实态先落；增益按当前模式 + 压制态重解，不允许借用户音乐事件抬 BGM。
        state = state.copy(userMusicActive = active)
        val (bgm, sfx) = resolveGains(state.mode, active, suppressedUntilMs != null)
        state = state.copy(bgmGain = bgm, sfxGain = sfx)
        lastMark = VolumeMark.PLAIN
        lastHint = null
        stats = stats.copy(successCount = stats.successCount + 1)
        guardInvariant()
        return state
    }

    private fun onSuppressBgm(untilMs: Long): VolumeState {
        suppressedUntilMs = untilMs
        state = state.copy(bgmGain = 0f)
        lastMark = VolumeMark.SUPPRESSED
        lastHint = null
        stats = stats.copy(successCount = stats.successCount + 1)
        return state
    }

    private fun onRestore(): VolumeState {
        suppressedUntilMs = null
        val allowed = state.mode != VolumeMode.MUTED && !state.userMusicActive
        val (bgm, sfx) = resolveGains(state.mode, state.userMusicActive, suppressed = false)
        state = if (allowed) state.copy(bgmGain = bgm, sfxGain = sfx) else state.copy(bgmGain = 0f)
        lastMark = VolumeMark.RESTORED
        lastHint = null
        stats = stats.copy(successCount = stats.successCount + 1)
        guardInvariant()
        return state
    }

    private fun applyMode(mode: VolumeMode) {
        val (bgm, sfx) = resolveGains(mode, state.userMusicActive, suppressedUntilMs != null)
        state = state.copy(mode = mode, bgmGain = bgm, sfxGain = sfx)
        lastMark = VolumeMark.PLAIN
        lastHint = null
        stats = stats.copy(successCount = stats.successCount + 1)
        guardInvariant()
    }

    /** 增益硬约束自检：越界或 bgm > sfx 落 Failed，不把矛盾状态留给视觉侧。 */
    private fun guardInvariant() {
        val broken = state.bgmGain < 0f || state.bgmGain > 1f ||
            state.sfxGain < 0f || state.sfxGain > 1f ||
            state.bgmGain > state.sfxGain
        if (broken) {
            stage = VolumeStage.Failed
            reason = "gain invariant broken"
        }
    }

    /**
     * 持久化：导出纯字符串键值对，供壳层落盘；不依赖任何 IO 类。
     */
    fun toPersist(): Map<String, String> = mapOf(
        "mode" to state.mode.name,
        "bgmGain" to state.bgmGain.toString(),
        "sfxGain" to state.sfxGain.toString(),
        "userMusicActive" to state.userMusicActive.toString(),
    )

    /**
     * 持久化回填：非法 / 缺失值一律回落 [fallback]，记 [VolumeMark.INVALID]，
     * 不抛异常。解析出的增益若自相矛盾（bgm > sfx 或越界），落 [VolumeStage.Failed]。
     */
    fun fromPersist(map: Map<String, String>, fallback: VolumeMode = VolumeMode.FULL): VolumeState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        var invalid = false

        val mode = runCatching { VolumeMode.valueOf(map["mode"] ?: "") }
            .getOrElse { invalid = true; fallback }
        val bgm = map["bgmGain"]?.toFloatOrNull() ?: run { invalid = true; null }
        val sfx = map["sfxGain"]?.toFloatOrNull() ?: run { invalid = true; null }
        val userActive = map["userMusicActive"]?.toBooleanStrictOrNull()
            ?: run { invalid = true; false }

        if (invalid) {
            state = resolveFallback(fallback, userActive)
            stage = VolumeStage.Degraded
            reason = null
            lastMark = VolumeMark.INVALID
            lastHint = null
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            return state
        }

        val loaded = VolumeState(mode, bgm ?: 0f, sfx ?: 0f, userActive)
        val broken = loaded.bgmGain < 0f || loaded.bgmGain > 1f ||
            loaded.sfxGain < 0f || loaded.sfxGain > 1f ||
            loaded.bgmGain > loaded.sfxGain
        return if (broken) {
            state = resolveFallback(fallback, userActive)
            stage = VolumeStage.Failed
            reason = "persisted gains violate invariant"
            lastMark = VolumeMark.INVALID
            lastHint = null
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            state
        } else {
            state = loaded
            stage = VolumeStage.Ready
            reason = null
            lastMark = VolumeMark.PLAIN
            lastHint = null
            state
        }
    }

    /** 按模式 / 用户音乐 / 压制态解析一对增益。 */
    private fun resolveGains(mode: VolumeMode, userActive: Boolean, suppressed: Boolean): Pair<Float, Float> =
        when (mode) {
            VolumeMode.MUTED -> 0f to 0f
            VolumeMode.SFX_ONLY -> 0f to SFX_FULL
            VolumeMode.FULL -> {
                val bgm = if (userActive || suppressed) 0f else BGM_FULL
                bgm to SFX_FULL
            }
        }

    /** 回落态：用 fallback 模式重解一份与当前事实一致的状态。 */
    private fun resolveFallback(mode: VolumeMode, userActive: Boolean): VolumeState {
        val (bgm, sfx) = resolveGains(mode, userActive, suppressed = false)
        return VolumeState(mode = mode, bgmGain = bgm, sfxGain = sfx, userMusicActive = userActive)
    }

    companion object {
        /** FULL 态配乐增益（配乐永远低于音效）。 */
        const val BGM_FULL: Float = 0.6f

        /** 音效满增益。 */
        const val SFX_FULL: Float = 1.0f

        /** 三态顺时针循环序。 */
        private val ORDER: List<VolumeMode> = listOf(
            VolumeMode.FULL, VolumeMode.SFX_ONLY, VolumeMode.MUTED,
        )
    }
}
