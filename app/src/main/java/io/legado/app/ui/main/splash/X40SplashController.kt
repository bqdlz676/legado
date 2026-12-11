package io.legado.app.ui.main.splash

import io.legado.app.core.inkburst.emit.Emitter
import io.legado.app.core.inkburst.emit.EmitterSpec
import io.legado.app.core.inkburst.field.FieldHost
import io.legado.app.core.inkburst.field.RectBounds
import io.legado.app.core.inkburst.field.WindField
import io.legado.app.core.inkburst.step.BurstParticle
import io.legado.app.core.inkburst.step.EulerIntegrator
import io.legado.app.core.inkburst.step.Recycler
import io.legado.app.core.inkburst.step.StepSpec
import io.legado.app.core.motion.spring.RestThresholds
import io.legado.app.core.motion.spring.SpringPreset
import io.legado.app.core.motion.spring.SpringRest
import io.legado.app.core.motion.spring.SpringSolver
import io.legado.app.core.motion.spring.SpringSpec
import io.legado.app.core.motion.spring.SpringState
import io.legado.app.ui.main.ParticleBudget
import io.legado.app.ui.main.TerrainDeviceTier
import io.legado.app.ui.main.TerrainDemSource
import kotlin.math.min

/**
 * X40 开场动画 · 物理与桥接控制器（纯 JVM；不持协程作用域、不注册任何监听 / 生命周期回调）。
 *
 * 〔物理口径 · 两套真实积分，不写第二套粒子〕
 *  - 绢帛展开、辉光扫掠、墨爆释放三股位移由 core `SpringSolver` 半隐式欧拉弹簧积分驱动：
 *    方程 a = -(k·x + c·v)/m，先更新速度再用新速度更新位移；质量 / 刚度 / 阻尼取 [SpringPreset]
 *    预设，参数可调；积分只认渲染层传入的 dt（秒），不读系统墙钟，帧率解耦。
 *  - 墨粒受力 / 位移 / 寿命全部走 core/inkburst 内核：[FieldHost] 风场 + 近邻互斥 + 边界软回弹 →
 *    [EulerIntegrator] 显式欧拉 + 阻力闭式指数衰减 + 重力仅叠垂直向 → [Recycler] 按剩余寿命分拣回收；
 *    本层不抄第二份积分 / 阻尼公式，只持有在场表、批次序号与已播时长。
 *
 * 〔阶段口径 · 弹簧静止推进，不用固定时长补间〕
 *  INK（墨爆）→ SILK（绢帛横向展开，辉光沿展开边缘扫过）→ REVEAL（双弹簧静止、粒子排空收口）。
 *  阶段迁移只看弹簧静止结论（双阈值入阈 / 帧数兜底），不按毫秒时间线切段。
 *
 * 〔低配降级口径〕档位只定单批粒数与并发上限（[ParticleBudget]，复用地图页同一双闸），
 *  INK / SILK / REVEAL 三阶段一律保留；寿命、阻力、重力、初速锥角、墨色 / 金辉画法高低档逐位一致。
 *
 * 〔纯度承诺〕无 IO、无 clock、无随机源（种子固定，批次序号混入 LCG）；同规格同 dt 序列两次推进可逐粒复算。
 */
class X40SplashController(
    /** 发射种子：固定值保证同规格两批爆发可逐粒复算，不读设备熵。 */
    private val seed: Int = DEFAULT_SEED,
) {

    /** 编排阶段：墨爆 → 绢帛展开 → 收口揭示。 */
    enum class Stage { INK, SILK, REVEAL }

    /** 单粒桥接态：core 步进快照 + 发射活力（活力决定寿长与初速分化，由 core 确定性序列产出）。 */
    private data class Slot(val particle: BurstParticle, val energy: Double)

    private var bounds: RectBounds = RectBounds(0.0, 0.0, 1.0, 1.0)
    private var tier: TerrainDeviceTier = TerrainDeviceTier.MID
    private var budget: ParticleBudget = ParticleBudget.forTier(tier)

    private val emitter = Emitter(
        EmitterSpec(
            // 屏幕 y 向下为正；基准角 -90° 即向上爆散，锥角向上半张。
            baseAngle = -Math.PI / 2.0,
            spread = Math.PI * 0.85,
            baseSpeed = BASE_SPEED_PX_PER_S,
            maxCount = budget.maxConcurrent,
            seed = seed,
        ),
    )

    private val stepSpec = StepSpec(
        drag = DRAG_COEFFICIENT,
        gravity = GRAVITY_PX_PER_S2,
        minLifeMs = MIN_LIFE_MS,
        maxLifeMs = MAX_LIFE_MS,
    )

    private val wind = WindField(
        baseWx = WIND_BASE_WX,
        baseWy = WIND_BASE_WY,
        gustAmp = WIND_GUST_AMP,
        gustFreq = WIND_GUST_FREQ,
        phase = WIND_PHASE,
    )

    private var field: FieldHost = FieldHost(
        bounds = bounds,
        wind = wind,
        repelRadius = REPEL_RADIUS_PX,
        repelStrength = REPEL_STRENGTH,
        restitution = BOUNCE_RESTITUTION,
    )

    /** 在场粒子（保序）；到期回收后槽位复用，不跨批保留悬空态。 */
    private var alive: List<Slot> = emptyList()
    private var batchSeq = 0
    private var elapsedMs = 0L
    private var burstSpawned = false
    private var frames = 0

    // 弹簧口径：offset = value - target（target 恒 1），平衡位置 0；value = 1 + offset。
    // 初值取 -1：value 从 0 起振，弹簧把 offset 拉回 0，value 归 1，欠阻尼档允许轻微过冲。
    private var burstSpring = SpringState(BURST_START_OFFSET, 0.0)
    private var silkSpring = SpringState(SILK_START_OFFSET, 0.0)
    private var glowSpring = SpringState(GLOW_START_OFFSET, 0.0)

    private val burstRest = SpringRest(REST_THRESHOLDS)
    private val silkRest = SpringRest(REST_THRESHOLDS)
    private val glowRest = SpringRest(REST_THRESHOLDS)

    private var stage: Stage = Stage.INK
    private var finished = false
    private var finishRequested = false

    /**
     * 视口尺寸变更（px）：边界重建、档位按短边 dp 重算、场组合器随边界重建。
     * 非法尺寸（≤0 / 非有限密度）沿用旧边界，不构成可回弹区域，不抛穿透。
     */
    fun resize(width: Int, height: Int, density: Float) {
        if (width <= 0 || height <= 0) return
        if (!density.isFinite() || density <= 0f) return
        bounds = RectBounds(0.0, 0.0, width.toDouble(), height.toDouble())
        val shortSideDp = minOf(width, height) / density
        tier = TerrainDemSource.deviceTier(shortSideDp)
        budget = ParticleBudget.forTier(tier)
        field = FieldHost(
            bounds = bounds,
            wind = wind,
            repelRadius = REPEL_RADIUS_PX,
            repelStrength = REPEL_STRENGTH,
            restitution = BOUNCE_RESTITUTION,
        )
    }

    /** 用户点击 / 滑动打断：立即收口直进主界面，不等弹簧静止、不等粒子排空。 */
    fun requestFinish() {
        finishRequested = true
    }

    /** 是否可收口：打断请求优先；否则 REVEAL 且粒子排空；全局帧数兜底强制收口。 */
    val isDone: Boolean
        get() = finished || finishRequested ||
            (stage == Stage.REVEAL && alive.isEmpty()) || frames >= MAX_FRAMES

    /**
     * 推进一帧。
     *
     * @param dtSec 步长（秒）；≤0 / 非有限视为坏帧，弹簧与粒子都不推进，寿命不倒扣、位置不回跳。
     */
    fun step(dtSec: Double) {
        if (finished) return
        val dt = if (dtSec.isFinite() && dtSec > 0.0) dtSec.coerceAtMost(MAX_DT_SEC) else 0.0
        lastDtSec = dt
        frames += 1

        advanceSprings()

        // 首批墨爆：首个有效帧在视口中心出生一批；之后不再连续补粒（开场只爆一次）。
        if (!burstSpawned && bounds.maxX > 0.0 && bounds.maxY > 0.0) {
            spawnBurst()
            burstSpawned = true
        }

        if (alive.isNotEmpty() && dt > 0.0) {
            stepParticles((dt * 1000.0).toLong())
        }
    }

    /** 弹簧推进与阶段迁移：INK 只看墨爆弹簧；进入 SILK 后绢帛 / 辉光双弹簧并行。 */
    private fun advanceSprings() {
        if (stage == Stage.INK) {
            burstSpring = SpringSolver.step(burstSpring, BURST_SPEC, lastDtSec)
            val verdict = burstRest.observe(burstSpring)
            if (verdict == RestThresholds.Verdict.RESTED ||
                verdict == RestThresholds.Verdict.CAPPED_REST
            ) {
                stage = Stage.SILK
            }
            return
        }
        silkSpring = SpringSolver.step(silkSpring, SILK_SPEC, lastDtSec)
        glowSpring = SpringSolver.step(glowSpring, GLOW_SPEC, lastDtSec)
        val silkVerdict = silkRest.observe(silkSpring)
        val glowVerdict = glowRest.observe(glowSpring)
        val silkDone = silkVerdict == RestThresholds.Verdict.RESTED ||
            silkVerdict == RestThresholds.Verdict.CAPPED_REST
        val glowDone = glowVerdict == RestThresholds.Verdict.RESTED ||
            glowVerdict == RestThresholds.Verdict.CAPPED_REST
        if (silkDone && glowDone) stage = Stage.REVEAL
    }

    /** 本帧步长（秒）：step() 入参钳零后透传弹簧；坏帧 ≤0 由积分器原样返回。 */
    private var lastDtSec: Double = 0.0

    /** 一批爆发：出生点视口中心；发射器按并发上限截断并留痕，寿命按活力确定性分化。 */
    private fun spawnBurst() {
        val want = min(budget.perBurst, budget.maxConcurrent)
        if (want == 0) return
        val cx = bounds.maxX / 2.0
        val cy = bounds.maxY / 2.0
        val result = emitter.emit(cx, cy, want, batchSeq++, FRAME_STEP_MS)
        val span = (stepSpec.maxLifeMs - stepSpec.minLifeMs).coerceAtLeast(0L)
        alive = result.particles.map { e ->
            val life = stepSpec.minLifeMs + (span * e.energy).toLong().coerceAtLeast(0L)
            Slot(
                particle = BurstParticle(
                    id = e.id,
                    x = e.x,
                    y = e.y,
                    vx = e.vx,
                    vy = e.vy,
                    lifeMs = life,
                    ageMs = 0L,
                ),
                energy = e.energy,
            )
        }
    }

    /** 粒子步进：场（风 / 互斥 / 回弹）→ 欧拉积分位移与寿命 → 回收到期粒；顺序固定便于回放。 */
    private fun stepParticles(dtMs: Long) {
        val dt = dtMs.coerceIn(1L, MAX_FRAME_MS)
        elapsedMs += dt
        val bare = alive.map { it.particle }
        val forced = field.apply(bare, elapsedMs, dt)
        val integrated = forced.map { EulerIntegrator.integrate(it, stepSpec, dt) }
        val recycled = Recycler.recycle(integrated)
        val byId = recycled.alive.associateBy { it.id }
        alive = alive.mapNotNull { slot ->
            byId[slot.particle.id]?.let { slot.copy(particle = it) }
        }
    }

    /** 渲染快照（只读；不暴露可变内部表）。 */
    fun snapshot(): Snapshot {
        val unfold = (1.0 + silkSpring.x).coerceIn(0.0, 1.0).toFloat()
        val glow = (1.0 + glowSpring.x).coerceIn(0.0, 1.0).toFloat()
        val burst = (1.0 + burstSpring.x).coerceIn(0.0, 1.0).toFloat()
        val span = (stepSpec.maxLifeMs - stepSpec.minLifeMs).coerceAtLeast(1L)
        val slots = alive.map { slot ->
            val p = slot.particle
            val life01 = (p.lifeMs.toDouble() / span).coerceIn(0.0, 1.0)
            ParticleSlot(
                x = p.x.toFloat(),
                y = p.y.toFloat(),
                alpha = life01.toFloat(),
                size = slot.energy.toFloat(),
                energy = slot.energy,
            )
        }
        return Snapshot(stage = stage, unfold = unfold, glow = glow, burst = burst, particles = slots)
    }

    /** 退出清理：在场表清空；本控制器本就不持监听 / 作用域，无其余常驻项可卸。 */
    fun dispose() {
        alive = emptyList()
        finished = true
    }

    /** 渲染层单粒快照：位置 px、寿命归一 alpha、活力分化的粒幅系数、活力原值。 */
    data class ParticleSlot(
        val x: Float,
        val y: Float,
        val alpha: Float,
        val size: Float,
        val energy: Double,
    )

    /** 渲染层整帧快照。 */
    data class Snapshot(
        val stage: Stage,
        val unfold: Float,
        val glow: Float,
        val burst: Float,
        val particles: List<ParticleSlot>,
    )

    private companion object {
        /** 固定种子：同规格两批爆发可逐粒复算；不读设备熵。 */
        const val DEFAULT_SEED: Int = 0x13579

        /** 名义帧步长（ms）：发射批不入积分，仅保留帧节奏口径（对齐地图页内核桥接）。 */
        const val FRAME_STEP_MS: Long = 16L

        /** 单帧步长上限（ms）：坏帧 / 掉帧步长钳到 50ms，寿命不被一帧倒扣光。 */
        const val MAX_FRAME_MS: Long = 50L

        /** 单帧步长上限（秒）：与 MAX_FRAME_MS 同一口径，供弹簧 dt 钳制。 */
        const val MAX_DT_SEC: Double = 0.05

        /** 全局帧数兜底：超过强制收口，防欠阻尼长尾永不静止（约 6s @60fps）。 */
        const val MAX_FRAMES: Int = 360

        /** 基准初速（px/秒）：墨爆外扩底速，活力在 [0.5,1.0] 分化速率。 */
        const val BASE_SPEED_PX_PER_S: Double = 150.0

        /** 阻力系数：指数衰减 exp(-k·dt) 的 k，闭式连续阻尼。 */
        const val DRAG_COEFFICIENT: Double = 1.9

        /** 重力加速度（px/秒²）：只叠加垂直向（屏幕 y 向下为正）。 */
        const val GRAVITY_PX_PER_S2: Double = 26.0

        /** 寿命区间（ms）：最短 / 最长，活力高者寿长。 */
        const val MIN_LIFE_MS: Long = 420L
        const val MAX_LIFE_MS: Long = 900L

        /** 风场基准分量（px/秒）与阵风幅值 / 频率 / 相位。 */
        const val WIND_BASE_WX: Double = 6.0
        const val WIND_BASE_WY: Double = -4.0
        const val WIND_GUST_AMP: Double = 9.0
        const val WIND_GUST_FREQ: Double = 1.7
        const val WIND_PHASE: Double = 0.0

        /** 近邻互斥半径（px）与强度（0..1）；重叠越深推得越猛。 */
        const val REPEL_RADIUS_PX: Double = 14.0
        const val REPEL_STRENGTH: Double = 0.55

        /** 边界回弹恢复系数 [0,1]：<1 每次反弹耗能，避免贴墙永久振荡。 */
        const val BOUNCE_RESTITUTION: Double = 0.42

        // —— 弹簧三参数（质量 / 刚度 / 阻尼），取 core 预设，可调 ——
        /** 墨爆释放：涟漪档，低刚度欠阻尼，活力荡开。 */
        val BURST_SPEC: SpringSpec = SpringPreset.RIPPLE.spec

        /** 绢帛展开：清墨档，轻度欠阻尼，极轻微过冲后归位，不飘不抖。 */
        val SILK_SPEC: SpringSpec = SpringPreset.INK_SETTLE.spec

        /** 辉光扫掠：涟漪档，随绢帛边缘一起荡开后落定。 */
        val GLOW_SPEC: SpringSpec = SpringPreset.RIPPLE.spec

        /**
         * 静止判定阈值：位移 0.004（归一值）、速度 0.02（归一/秒）、最长 300 帧兜底。
         * 为什么不用 core 默认：默认 0.5px / 2px/s 是 px 口径，本层位移是归一 0..1，阈值需按同量级收紧。
         */
        val REST_THRESHOLDS: RestThresholds = RestThresholds(
            dispThreshold = 0.004,
            velThreshold = 0.02,
            maxFrames = 300,
        )

        /** 弹簧初值 offset：value 从 0 起振（target 恒 1）。 */
        const val BURST_START_OFFSET: Double = -1.0
        const val SILK_START_OFFSET: Double = -1.0
        const val GLOW_START_OFFSET: Double = -1.0
    }
}
