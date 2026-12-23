package io.legado.app.ui.config.diag.bridge

import io.legado.app.core.host.volumetristate.VolumeEvent
import io.legado.app.core.host.volumetristate.VolumeMode
import io.legado.app.core.host.volumetristate.VolumeTriStateHost
import io.legado.app.ui.config.diag.DiagBlock

/**
 * 喇叭三态 app ↔ core 接线桥（纯 JVM）。
 *
 * 职责：把三态切换 / 用户音乐事实 / 压制恢复翻译成 core [VolumeTriStateHost.dispatch]；
 * 增益硬约束（bgm ≤ sfx）与用户音乐优先规则收口在 core，本桥只回读状态与统计。
 */
class VolumeTriStateBridge(
    private val host: VolumeTriStateHost = VolumeTriStateHost(),
) {

    /** 顺时针循环三态：FULL → SFX_ONLY → MUTED → FULL。 */
    fun toggle() {
        host.dispatch(VolumeEvent.Toggle)
    }

    /** 直接指定三态。 */
    fun setMode(mode: VolumeMode) {
        host.dispatch(VolumeEvent.SetMode(mode))
    }

    /** 用户音乐起 / 停（事实态）。 */
    fun userMusic(active: Boolean) {
        host.dispatch(VolumeEvent.UserMusic(active))
    }

    /** 压制 BGM 至指定时间戳；Host 不取系统时钟。 */
    fun suppressBgm(untilMs: Long) {
        host.dispatch(VolumeEvent.SuppressBgm(untilMs))
    }

    /** 解除 BGM 压制。 */
    fun restore() {
        host.dispatch(VolumeEvent.Restore)
    }

    /** 持久化回填；非法 / 缺失值由 core 回落 fallback 并记 Degraded。 */
    fun fromPersist(map: Map<String, String>, fallback: VolumeMode = VolumeMode.FULL) {
        host.fromPersist(map, fallback)
    }

    /** 当前 core 显式状态名（Ready / Degraded / Failed，音量域无 Empty）。 */
    fun stageName(): String = host.stage.name

    /** Failed 携带的原因；常规态为空串。 */
    fun reason(): String = host.reason ?: ""

    /** 最近一次处置标记。 */
    fun lastMark(): String = host.lastMark.name

    /** 累计统计只读快照。 */
    fun stats(): Map<String, Long> =
        host.stats.snapshot().mapValues { it.value.toLong() }

    /** 收口为面板只读视图模型。 */
    fun diag(): DiagBlock {
        val state = host.state
        val summary = "模式 ${state.mode.name} · 配乐 ${"%.2f".format(state.bgmGain)} · " +
            "音效 ${"%.2f".format(state.sfxGain)}" +
            if (state.userMusicActive) " · 用户音乐在响" else ""
        return DiagBlock(
            hostKey = "volumetristate",
            title = "音量三态",
            stage = stageName(),
            reason = reason(),
            summary = summary,
            stats = stats(),
        )
    }
}
