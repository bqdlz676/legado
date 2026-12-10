package io.legado.app.core.host.frostglass

import io.legado.app.core.host.frostglass.FrostGlassEvent
import io.legado.app.core.host.frostglass.FrostGlassMark
import io.legado.app.core.host.frostglass.FrostGlassStage
import io.legado.app.core.host.frostglass.FrostGlassStats
import io.legado.app.core.host.frostglass.GlassMode
import io.legado.app.core.host.frostglass.GlassSpec
import io.legado.app.core.host.frostglass.GlassState

/**
 * 磨砂毛玻璃状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - ① 四档内置规格：NONE 全零、LIGHT 6/0.10/1.05/0.12、MEDIUM 12/0.18/1.15/0.18、
 *   HEAVY 20/0.26/1.25/0.24；自定义规格覆盖内置时档位保持不变，计 `overridden`。
 * - ② 设备不支持模糊（supported=false）一律回落 NONE，模糊半径归零并清 tint，计 `fallback`。
 * - ③ blurRadiusDp 钳到 [0, 32]、tintAlpha 钳到 [0, 0.5]、saturate 钳到 [1, 1.5]，越界计 `clamped`。
 * - ④ 低端机：自定义规格 blur > 16 时自动降一档 mode，计 `autoDown`。
 * - ⑤ `SetMode(NONE)` 后规格缓存保留可复用；再切回直接命中缓存，计 `cached`。
 * - ⑥ 四态 Ready / Degraded（有 fallback / autoDown）/ Empty（未设模式）/ Failed（携带 reason）。
 *
 * Host 不取系统时钟、不碰平台类型；非有限浮点输入进 Failed，不产生 NaN 状态。
 */
class FrostGlassHost {

    private companion object {
        /** 四档内置规格（判据①）。 */
        val BUILTIN: Map<GlassMode, GlassSpec> = mapOf(
            GlassMode.NONE to GlassSpec(0f, 0f, 1f, 0f),
            GlassMode.LIGHT to GlassSpec(6f, 0.10f, 1.05f, 0.12f),
            GlassMode.MEDIUM to GlassSpec(12f, 0.18f, 1.15f, 0.18f),
            GlassMode.HEAVY to GlassSpec(20f, 0.26f, 1.25f, 0.24f),
        )

        /** 档位顺序表：索引越小越通透，自动降档沿此表下移。 */
        val TIER_ORDER: List<GlassMode> = listOf(
            GlassMode.NONE,
            GlassMode.LIGHT,
            GlassMode.MEDIUM,
            GlassMode.HEAVY,
        )

        const val MIN_BLUR = 0f
        const val MAX_BLUR = 32f
        const val MIN_TINT = 0f
        const val MAX_TINT = 0.5f
        const val MIN_SATURATE = 1f
        const val MAX_SATURATE = 1.5f

        /** 低端机降档模糊半径阈值（dp，判据④）。 */
        const val AUTODOWN_BLUR = 16f
    }

    /** 当前视图快照（不可变，外部只读）。 */
    var state: GlassState = GlassState(
        mode = GlassMode.NONE,
        spec = BUILTIN.getValue(GlassMode.NONE),
        supported = true,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: FrostGlassStage = FrostGlassStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: FrostGlassMark = FrostGlassMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: FrostGlassStats = FrostGlassStats.Empty
        private set

    /** 当前档位（Empty 态以 NONE 为哨兵）。 */
    private var mode: GlassMode = GlassMode.NONE

    /** 设备是否支持模糊。 */
    private var supported: Boolean = true

    /** 是否曾被显式设过模式；false 视为 Empty。 */
    private var everSet: Boolean = false

    /** 一旦发生回落 / 降档，后续常规态按 Degraded 出。 */
    private var degraded: Boolean = false

    /** 各档位已缓存的自定义规格；切档命中即计 cached（判据⑤）。 */
    private val customCache: MutableMap<GlassMode, GlassSpec> = mutableMapOf()

    /** 回落前的档位，供重新启用模糊能力时恢复。 */
    private var savedMode: GlassMode? = null

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: FrostGlassEvent): GlassState {
        if (event !is FrostGlassEvent.Reset) {
            stats = stats.copy(eventTotal = stats.eventTotal + 1)
        }
        return when (event) {
            is FrostGlassEvent.SetMode -> onSetMode(event.mode)
            is FrostGlassEvent.SetSpec -> onSetSpec(event.spec)
            is FrostGlassEvent.SetSupported -> onSetSupported(event.on)
            is FrostGlassEvent.Reset -> onReset()
        }
    }

    private fun onSetMode(target: GlassMode): GlassState {
        if (stage == FrostGlassStage.Failed) {
            reject()
            return state
        }
        if (!supported) {
            // 已处回落态：不再重复计 fallback，档位保持 NONE。
            return state
        }
        val cached = customCache[target]
        if (cached != null) {
            this.mode = target
            this.state = state.copy(mode = target, spec = cached, supported = true)
            everSet = true
            lastMark = FrostGlassMark.CACHED
            stats = stats.copy(
                cachedCount = stats.cachedCount + 1,
                successCount = stats.successCount + 1,
            )
            refreshStage()
            return state
        }
        this.mode = target
        this.state = state.copy(
            mode = target,
            spec = BUILTIN.getValue(target),
            supported = true,
        )
        everSet = true
        lastMark = FrostGlassMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return state
    }

    private fun onSetSpec(raw: GlassSpec): GlassState {
        if (stage == FrostGlassStage.Failed) {
            reject()
            return state
        }
        if (!raw.blurRadiusDp.isFinite() || !raw.tintAlpha.isFinite() ||
            !raw.saturate.isFinite() || !raw.borderAlpha.isFinite()
        ) {
            fail("规格含非有限浮点值：$raw")
            return state
        }
        var clamped = false
        val blur = raw.blurRadiusDp.coerceIn(MIN_BLUR, MAX_BLUR)
        if (blur != raw.blurRadiusDp) clamped = true
        val tint = raw.tintAlpha.coerceIn(MIN_TINT, MAX_TINT)
        if (tint != raw.tintAlpha) clamped = true
        val saturate = raw.saturate.coerceIn(MIN_SATURATE, MAX_SATURATE)
        if (saturate != raw.saturate) clamped = true
        val clean = GlassSpec(
            blurRadiusDp = blur,
            tintAlpha = tint,
            saturate = saturate,
            borderAlpha = raw.borderAlpha,
        )
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }

        var working = if (everSet) this.mode else GlassMode.MEDIUM
        var autoDown = false
        if (clean.blurRadiusDp > AUTODOWN_BLUR) {
            val idx = TIER_ORDER.indexOf(working)
            val down = (idx - 1).coerceAtLeast(0)
            working = TIER_ORDER[down]
            degraded = true
            autoDown = true
            stats = stats.copy(autoDownCount = stats.autoDownCount + 1)
        }

        customCache[working] = clean
        this.mode = working
        this.state = state.copy(mode = working, spec = clean, supported = supported)
        everSet = true
        lastMark = when {
            clamped -> FrostGlassMark.CLAMPED
            autoDown -> FrostGlassMark.AUTODOWN
            else -> FrostGlassMark.OVERRIDDEN
        }
        stats = stats.copy(
            overriddenCount = stats.overriddenCount + 1,
            successCount = stats.successCount + 1,
        )

        if (!supported) {
            applyFallback()
        }
        refreshStage()
        return state
    }

    private fun onSetSupported(on: Boolean): GlassState {
        if (stage == FrostGlassStage.Failed) {
            reject()
            return state
        }
        if (on == supported) {
            lastMark = FrostGlassMark.PLAIN
            return state
        }
        supported = on
        if (!on) {
            savedMode = this.mode
            applyFallback()
            refreshStage()
            return state
        }
        val restore = savedMode ?: GlassMode.NONE
        val restoreSpec = customCache[restore] ?: BUILTIN.getValue(restore)
        this.mode = restore
        this.state = state.copy(mode = restore, spec = restoreSpec, supported = true)
        lastMark = FrostGlassMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return state
    }

    private fun onReset(): GlassState {
        mode = GlassMode.NONE
        supported = true
        everSet = false
        degraded = false
        customCache.clear()
        savedMode = null
        reason = null
        lastMark = FrostGlassMark.PLAIN
        state = GlassState(
            mode = GlassMode.NONE,
            spec = BUILTIN.getValue(GlassMode.NONE),
            supported = true,
        )
        stage = FrostGlassStage.Empty
        return state
    }

    /** 回落通透态：档位 NONE、规格全零、清 tint（判据②）。 */
    private fun applyFallback() {
        this.mode = GlassMode.NONE
        this.state = state.copy(
            mode = GlassMode.NONE,
            spec = BUILTIN.getValue(GlassMode.NONE),
            supported = false,
        )
        degraded = true
        lastMark = FrostGlassMark.FALLBACK
        stats = stats.copy(
            fallbackCount = stats.fallbackCount + 1,
            successCount = stats.successCount + 1,
        )
    }

    private fun refreshStage() {
        stage = when {
            stage == FrostGlassStage.Failed -> FrostGlassStage.Failed
            !everSet -> FrostGlassStage.Empty
            degraded -> FrostGlassStage.Degraded
            else -> FrostGlassStage.Ready
        }
    }

    private fun reject() {
        lastMark = FrostGlassMark.REJECTED
        stats = stats.copy(
            rejectedCount = stats.rejectedCount + 1,
            invalidCount = stats.invalidCount + 1,
        )
    }

    private fun fail(reason: String) {
        this.reason = reason
        stage = FrostGlassStage.Failed
        lastMark = FrostGlassMark.INVALID
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }
}
