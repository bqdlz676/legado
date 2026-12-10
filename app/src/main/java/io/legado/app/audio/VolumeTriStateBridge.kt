package io.legado.app.audio

import io.legado.app.core.host.volumetristate.VolumeEvent
import io.legado.app.core.host.volumetristate.VolumeMark
import io.legado.app.core.host.volumetristate.VolumeMode
import io.legado.app.core.host.volumetristate.VolumeStage
import io.legado.app.core.host.volumetristate.VolumeState
import io.legado.app.core.host.volumetristate.VolumeTriStateHost
import io.legado.app.core.host.volumetristate.VolumeTriStateStats

/**
 * 喇叭三态 app ↔ core 接线桥（纯 JVM，无容器 / Dispatcher 依赖）。
 *
 * 口径适配（差异全部收口在本桥，core 与 app 可见行为均不改）：
 * - 枚举翻译：app [SfxMode] ALL / SFX_ONLY / MUTED ↔ core [VolumeMode] FULL / SFX_ONLY /
 *   MUTED；循环序两侧一致 ALL → SFX_ONLY → MUTED → ALL。
 * - 增益约束：core 保持 bgm ≤ sfx、增益 ∈ [0,1]，BGM_FULL = 0.6、SFX_FULL = 1.0；
 *   app 三态枚举本身不持有增益，桥只回读 core 增益快照，不替换 app 落盘口径（Int code）。
 * - 事实态：用户音乐起 / 停经 [userMusic] 落事实态，切模式不改写它；压制 / 恢复经
 *   [suppressBgm] / [restore]，untilMs 由调用方传参，Host 不取系统钟。
 *
 * 持有方式：桥实例由设置页 / 阅读底栏装配侧持有；Host 为桥内部私有字段。
 */
class VolumeTriStateBridge(
    private val host: VolumeTriStateHost = VolumeTriStateHost(),
) {

    /** 顺时针循环三态；返回落盘后的 app 枚举。 */
    fun toggle(): SfxMode {
        host.dispatch(VolumeEvent.Toggle)
        return toApp(host.state.mode)
    }

    /** 直接指定三态（app 枚举入参）。 */
    fun setMode(mode: SfxMode) {
        host.dispatch(VolumeEvent.SetMode(toCore(mode)))
    }

    /** 用户音乐起 / 停（事实态）。 */
    fun userMusic(active: Boolean) {
        host.dispatch(VolumeEvent.UserMusic(active))
    }

    /** 交战爆音瞬间压低 BGM；untilMs 由调用方传参。 */
    fun suppressBgm(untilMs: Long) {
        host.dispatch(VolumeEvent.SuppressBgm(untilMs))
    }

    /** 解除 BGM 压制；仅在模式允许且无用户音乐时恢复。 */
    fun restore() {
        host.dispatch(VolumeEvent.Restore)
    }

    /** 持久化快照（core 口径 Map）。 */
    fun toPersist(): Map<String, String> = host.toPersist()

    /** 从持久化记录恢复；缺失 / 非法回落 fallback。 */
    fun fromPersist(map: Map<String, String>, fallback: SfxMode = SfxMode.DEFAULT) {
        host.fromPersist(map, toCore(fallback))
    }

    /** 当前音量状态只读副本。 */
    fun state(): VolumeState = host.state

    /** 宿主三态。 */
    fun stage(): VolumeStage = host.stage

    /** 坏状态可读原因；常规为 null。 */
    fun reason(): String? = host.reason

    /** 最近一次处置标记。 */
    fun lastMark(): VolumeMark = host.lastMark

    /** 最近一次可读提示码；无则 null。 */
    fun lastHint(): String? = host.lastHint

    /** 累计统计只读快照。 */
    fun stats(): VolumeTriStateStats = host.stats

    /** app 枚举 → core 枚举。 */
    private fun toCore(mode: SfxMode): VolumeMode = when (mode) {
        SfxMode.ALL -> VolumeMode.FULL
        SfxMode.SFX_ONLY -> VolumeMode.SFX_ONLY
        SfxMode.MUTED -> VolumeMode.MUTED
    }

    /** core 枚举 → app 枚举。 */
    private fun toApp(mode: VolumeMode): SfxMode = when (mode) {
        VolumeMode.FULL -> SfxMode.ALL
        VolumeMode.SFX_ONLY -> SfxMode.SFX_ONLY
        VolumeMode.MUTED -> SfxMode.MUTED
    }
}
