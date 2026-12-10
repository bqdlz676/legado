package io.legado.app.core.host.silktexture

import io.legado.app.core.host.silktexture.SilkMark
import io.legado.app.core.host.silktexture.SilkSpec
import io.legado.app.core.host.silktexture.SilkStage
import io.legado.app.core.host.silktexture.SilkState
import io.legado.app.core.host.silktexture.SilkTextureEvent
import io.legado.app.core.host.silktexture.SilkTextureStats
import kotlin.math.min

/**
 * 绢帛纹理状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - ① grainScale 钳到 [0.5, 4.0]、opacity 钳到 [0.02, 0.35]，越界计 clamped。
 * - ② weaveAngleDeg 归一到 (-180, 180]，越界按取模归一计 normalized。
 * - ③ dpiBucket 分档：<240 → 1、240–480 → 2、>480 → 3；dpi ≤0 按 2 档计 invalid。
 * - ④ tileCount 与 dpiBucket 一一对应（1→1、2→2、3→3），保证无缝平铺计 tiled。
 * - ⑤ seed 变更后同一 spec 的 tileCount 不变，纹理可复现计 reproducible。
 * - ⑥ 四态 Ready / Degraded（clamped / normalized / invalid）/ Empty（未设规格）/ Failed。
 *
 * Host 不取系统时钟、不碰平台类型；非有限浮点输入进 Failed，不产生 NaN 状态。
 */
class SilkTextureHost {

    private companion object {
        /** 颗粒尺度下限（判据①）。 */
        const val GRAIN_MIN = 0.5f

        /** 颗粒尺度上限。 */
        const val GRAIN_MAX = 4f

        /** 不透明度下限（判据①）。 */
        const val OPACITY_MIN = 0.02f

        /** 不透明度上限。 */
        const val OPACITY_MAX = 0.35f

        /** 非法 DPI 兜底档（判据③）。 */
        const val FALLBACK_BUCKET = 2

        /** 低清档上界：dpi < 240 归 1 档。 */
        const val DPI_LOW_MAX = 240

        /** 高清档上界：240 ≤ dpi ≤ 480 归 2 档。 */
        const val DPI_HIGH_MAX = 480

        /** 未设规格时的兜底颗粒尺度。 */
        const val DEFAULT_GRAIN = 1f

        /** 未设规格时的兜底不透明度。 */
        const val DEFAULT_OPACITY = 0.1f
    }

    /** 当前绢帛快照（不可变，外部只读）。 */
    var state: SilkState = SilkState(
        spec = SilkSpec(grainScale = DEFAULT_GRAIN, weaveAngleDeg = 0f, opacity = DEFAULT_OPACITY, seed = 0),
        dpiBucket = FALLBACK_BUCKET,
        tileCount = FALLBACK_BUCKET,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: SilkStage = SilkStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: SilkMark = SilkMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: SilkTextureStats = SilkTextureStats.Empty
        private set

    /** 当前规格；未设为 null。 */
    private var spec: SilkSpec? = null

    /** 当前 DPI 分档。 */
    private var bucket: Int = FALLBACK_BUCKET

    /** 当前平铺块数。 */
    private var tileCount: Int = FALLBACK_BUCKET

    /** 降级置位：发生过 clamped / normalized / invalid 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: SilkTextureEvent): SilkState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is SilkTextureEvent.SetSpec -> onSetSpec(event.spec)
            is SilkTextureEvent.SetDpi -> onSetDpi(event.dpi)
            is SilkTextureEvent.Reset -> onReset()
        }
    }

    private fun onSetSpec(raw: SilkSpec): SilkState {
        if (stage == SilkStage.Failed) {
            return reject()
        }
        if (!raw.grainScale.isFinite() || !raw.weaveAngleDeg.isFinite() || !raw.opacity.isFinite()) {
            fail("规格含非有限浮点值：$raw")
            return publish()
        }

        var clamped = false
        val grain = raw.grainScale.coerceIn(GRAIN_MIN, GRAIN_MAX)
        if (grain != raw.grainScale) {
            clamped = true
        }
        val opacity = raw.opacity.coerceIn(OPACITY_MIN, OPACITY_MAX)
        if (opacity != raw.opacity) {
            clamped = true
        }

        val angle = normalizeAngle(raw.weaveAngleDeg)
        val normalized = angle != raw.weaveAngleDeg

        val previous = spec
        if (previous != null && previous.seed != raw.seed && tileCount == tileCountOf(bucket)) {
            stats = stats.copy(reproducibleCount = stats.reproducibleCount + 1)
        }

        val next = SilkSpec(grainScale = grain, weaveAngleDeg = angle, opacity = opacity, seed = raw.seed)
        spec = next
        tileCount = tileCountOf(bucket)
        stats = stats.copy(tiledCount = stats.tiledCount + 1)

        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (normalized) {
            degraded = true
            stats = stats.copy(normalizedCount = stats.normalizedCount + 1)
        }
        lastMark = when {
            clamped -> SilkMark.CLAMPED
            normalized -> SilkMark.NORMALIZED
            else -> SilkMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetDpi(dpi: Int): SilkState {
        if (stage == SilkStage.Failed) {
            return reject()
        }
        if (dpi <= 0) {
            bucket = FALLBACK_BUCKET
            tileCount = tileCountOf(bucket)
            degraded = true
            lastMark = SilkMark.INVALID
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            refreshStage()
            return publish()
        }
        bucket = when {
            dpi < DPI_LOW_MAX -> 1
            dpi <= DPI_HIGH_MAX -> 2
            else -> 3
        }
        tileCount = tileCountOf(bucket)
        stats = stats.copy(tiledCount = stats.tiledCount + 1)
        lastMark = SilkMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): SilkState {
        spec = null
        bucket = FALLBACK_BUCKET
        tileCount = FALLBACK_BUCKET
        degraded = false
        stage = SilkStage.Empty
        reason = null
        lastMark = SilkMark.PLAIN
        return publish()
    }

    /** 平铺块数与分档一一对应（判据④）：1→1、2→2、3→3。 */
    private fun tileCountOf(bucketValue: Int): Int = min(bucketValue, 3)

    /** 角度归一到 (-180, 180]：先按 360 取模，再把越界半圈平移回主区间。 */
    private fun normalizeAngle(raw: Float): Float {
        var x = raw % 360f
        if (x > 180f) {
            x -= 360f
        }
        if (x <= -180f) {
            x += 360f
        }
        return x
    }

    private fun refreshStage() {
        if (stage == SilkStage.Failed) {
            return
        }
        stage = when {
            spec == null -> SilkStage.Empty
            degraded -> SilkStage.Degraded
            else -> SilkStage.Ready
        }
    }

    private fun reject(): SilkState {
        lastMark = SilkMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = SilkStage.Failed
        lastMark = SilkMark.INVALID
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }

    private fun publish(): SilkState {
        val current = spec ?: SilkSpec(grainScale = DEFAULT_GRAIN, weaveAngleDeg = 0f, opacity = DEFAULT_OPACITY, seed = 0)
        val next = SilkState(spec = current, dpiBucket = bucket, tileCount = tileCount)
        state = next
        return next
    }
}
