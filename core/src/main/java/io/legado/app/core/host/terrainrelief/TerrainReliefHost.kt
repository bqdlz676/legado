package io.legado.app.core.host.terrainrelief

import io.legado.app.core.host.terrainrelief.ReliefEvent
import io.legado.app.core.host.terrainrelief.ReliefMark
import io.legado.app.core.host.terrainrelief.ReliefSpec
import io.legado.app.core.host.terrainrelief.ReliefStage
import io.legado.app.core.host.terrainrelief.ReliefState
import io.legado.app.core.host.terrainrelief.TerrainReliefStats
import kotlin.math.ceil

/**
 * 地形隆起状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - ① baseDp 钳到 [0, 80]、amplitudeDp 钳到 [0, 120]、layers 钳到 [1, 5]，越界计 `clamped`。
 * - ② lightAzimuthDeg 归一到 [0, 360)，越界取模计 `normalized`。
 * - ③ cameraTiltDeg 钳到 [0, 60]；tilt 超过 45 度时 layers 自动降 1（省算力）计 `autoDown`。
 * - ④ meshVertices 按视口面积与层数估算（每 10000dp² 每层 120 顶点，上限 40000），超上限钳并计 `capped`。
 * - ⑤ 视口为 0 或负值进 Empty（未布局）。
 * - ⑥ 四态 Ready / Degraded（有 clamped / autoDown / capped）/ Empty / Failed（携带 reason）。
 *
 * Host 不取系统时钟、不碰平台类型；非有限浮点输入进 Failed，不产生 NaN 状态。
 */
class TerrainReliefHost {

    private companion object {
        const val BASE_MIN = 0f
        const val BASE_MAX = 80f
        const val AMP_MIN = 0f
        const val AMP_MAX = 120f
        const val LAYERS_MIN = 1
        const val LAYERS_MAX = 5
        const val TILT_MIN = 0f
        const val TILT_MAX = 60f

        /** 倾角降层阈值（度，判据③）。 */
        const val TILT_AUTODOWN = 45f

        const val AZIMUTH_FULL = 360f

        /** 面积单位：每 10000dp² 为一段（判据④）。 */
        const val AREA_UNIT = 10000f

        /** 每段每层顶点数（判据④）。 */
        const val VERTICES_PER_UNIT_LAYER = 120

        /** 网格顶点硬上限（判据④）。 */
        const val MAX_VERTICES = 40000
    }

    /** 当前视图快照（不可变，外部只读）。 */
    var state: ReliefState = ReliefState(
        spec = ReliefSpec(0f, 0f, LAYERS_MIN, 0f),
        cameraTiltDeg = 0f,
        meshVertices = 0,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReliefStage = ReliefStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReliefMark = ReliefMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: TerrainReliefStats = TerrainReliefStats.Empty
        private set

    private var spec: ReliefSpec = ReliefSpec(0f, 0f, LAYERS_MIN, 0f)
    private var tilt: Float = 0f
    private var wDp: Float = 0f
    private var hDp: Float = 0f
    private var specSet: Boolean = false
    private var viewportSet: Boolean = false
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReliefEvent): ReliefState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReliefEvent.SetSpec -> onSetSpec(event.spec)
            is ReliefEvent.SetTilt -> onSetTilt(event.deg)
            is ReliefEvent.SetViewport -> onSetViewport(event.wDp, event.hDp)
            is ReliefEvent.Reset -> onReset()
        }
    }

    private fun onSetSpec(raw: ReliefSpec): ReliefState {
        if (stage == ReliefStage.Failed) {
            reject()
            return state
        }
        if (!raw.baseDp.isFinite() || !raw.amplitudeDp.isFinite() || !raw.lightAzimuthDeg.isFinite()) {
            fail("地形规格含非有限浮点值：$raw")
            return state
        }
        var clamped = false
        val base = raw.baseDp.coerceIn(BASE_MIN, BASE_MAX)
        if (base != raw.baseDp) clamped = true
        val amp = raw.amplitudeDp.coerceIn(AMP_MIN, AMP_MAX)
        if (amp != raw.amplitudeDp) clamped = true
        val layers = raw.layers.coerceIn(LAYERS_MIN, LAYERS_MAX)
        if (layers != raw.layers) clamped = true

        var normalized = false
        val az = raw.lightAzimuthDeg
        val azNorm = ((az % AZIMUTH_FULL) + AZIMUTH_FULL) % AZIMUTH_FULL
        if (az < 0f || az >= AZIMUTH_FULL) {
            normalized = true
        }

        spec = ReliefSpec(
            baseDp = base,
            amplitudeDp = amp,
            layers = layers,
            lightAzimuthDeg = azNorm,
        )
        specSet = true
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (normalized) {
            degraded = true
            stats = stats.copy(normalizedCount = stats.normalizedCount + 1)
        }
        lastMark = when {
            clamped -> ReliefMark.CLAMPED
            normalized -> ReliefMark.NORMALIZED
            else -> ReliefMark.PLAIN
        }
        recomputeMesh()
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return state
    }

    private fun onSetTilt(deg: Float): ReliefState {
        if (stage == ReliefStage.Failed) {
            reject()
            return state
        }
        if (!deg.isFinite()) {
            fail("倾角非有限值：$deg")
            return state
        }
        var clamped = false
        val clean = deg.coerceIn(TILT_MIN, TILT_MAX)
        if (clean != deg) clamped = true
        tilt = clean

        var autoDown = false
        if (tilt > TILT_AUTODOWN) {
            autoDown = true
            degraded = true
            stats = stats.copy(autoDownCount = stats.autoDownCount + 1)
        }
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = when {
            autoDown -> ReliefMark.AUTODOWN
            clamped -> ReliefMark.CLAMPED
            else -> ReliefMark.PLAIN
        }
        recomputeMesh()
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return state
    }

    private fun onSetViewport(w: Float, h: Float): ReliefState {
        if (stage == ReliefStage.Failed) {
            reject()
            return state
        }
        if (!w.isFinite() || !h.isFinite()) {
            fail("视口尺寸含非有限浮点值：($w, $h)")
            return state
        }
        if (w <= 0f || h <= 0f) {
            viewportSet = false
            wDp = 0f
            hDp = 0f
            lastMark = ReliefMark.PLAIN
            recomputeMesh()
            refreshStage()
            return state
        }
        wDp = w
        hDp = h
        viewportSet = true
        lastMark = ReliefMark.PLAIN
        recomputeMesh()
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return state
    }

    private fun onReset(): ReliefState {
        spec = ReliefSpec(0f, 0f, LAYERS_MIN, 0f)
        tilt = 0f
        wDp = 0f
        hDp = 0f
        specSet = false
        viewportSet = false
        degraded = false
        reason = null
        lastMark = ReliefMark.PLAIN
        state = ReliefState(
            spec = ReliefSpec(0f, 0f, LAYERS_MIN, 0f),
            cameraTiltDeg = 0f,
            meshVertices = 0,
        )
        stage = ReliefStage.Empty
        return state
    }

    /** 当前生效层数：倾角超 45 度降 1 层，下限 1（判据③）。 */
    private fun effectiveLayers(): Int {
        return if (tilt > TILT_AUTODOWN) {
            (spec.layers - 1).coerceAtLeast(LAYERS_MIN)
        } else {
            spec.layers
        }
    }

    /** 按视口面积与层数估算网格顶点，超 40000 封顶（判据④）。 */
    private fun recomputeMesh() {
        if (!viewportSet || !specSet) {
            state = state.copy(meshVertices = 0)
            return
        }
        val area = wDp * hDp
        val segments = ceil(area / AREA_UNIT).toInt()
        val raw = segments * effectiveLayers() * VERTICES_PER_UNIT_LAYER
        val capped = raw > MAX_VERTICES
        val vertices = if (capped) MAX_VERTICES else raw
        if (capped) {
            degraded = true
            stats = stats.copy(cappedCount = stats.cappedCount + 1)
        }
        state = state.copy(
            spec = spec,
            cameraTiltDeg = tilt,
            meshVertices = vertices,
        )
    }

    private fun refreshStage() {
        stage = when {
            stage == ReliefStage.Failed -> ReliefStage.Failed
            !specSet || !viewportSet -> ReliefStage.Empty
            degraded -> ReliefStage.Degraded
            else -> ReliefStage.Ready
        }
    }

    private fun reject() {
        lastMark = ReliefMark.REJECTED
        stats = stats.copy(
            rejectedCount = stats.rejectedCount + 1,
            invalidCount = stats.invalidCount + 1,
        )
    }

    private fun fail(reason: String) {
        this.reason = reason
        stage = ReliefStage.Failed
        lastMark = ReliefMark.INVALID
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }
}
