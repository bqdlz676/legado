package io.legado.app.ui.main

import io.legado.app.core.inkburst.emit.Emitter
import io.legado.app.core.inkburst.emit.EmitterSpec
import io.legado.app.core.inkburst.field.FieldHost
import io.legado.app.core.inkburst.field.RectBounds
import io.legado.app.core.inkburst.field.WindField
import io.legado.app.core.inkburst.step.BurstParticle
import io.legado.app.core.inkburst.step.EulerIntegrator
import io.legado.app.core.inkburst.step.Recycler
import io.legado.app.core.inkburst.step.StepSpec
import kotlin.math.min

/**
 * 墨爆粒子自适应预算（app 侧桥接口径）。
 *
 * 〔档位只定并发头room，不砍视觉〕HIGH / MID / LOW 三档只调整单爆发粒数与在场并发上限，
 * 粒子寿命、阻力、重力、初速锥角、墨色 / 金辉画法高低档逐位一致；低配机不靠减粒子换帧率，
 * 超并发走池位复用（见 [InkBurstController]），效果项全程不砍。
 *
 * @property perBurst 单次爆发请求粒数（发射器上限截断另计）
 * @property maxConcurrent 在场粒子并发安全上限（OOM 闸；超出先回收最老一批）
 */
data class ParticleBudget(
    val perBurst: Int,
    val maxConcurrent: Int,
) {
    companion object {
        /** 按设备档位取预算；档位口径与地形网格 `TerrainDemSource.deviceTier` 同一双闸。 */
        fun forTier(tier: TerrainDeviceTier): ParticleBudget = when (tier) {
            TerrainDeviceTier.HIGH -> ParticleBudget(perBurst = 96, maxConcurrent = 256)
            TerrainDeviceTier.MID -> ParticleBudget(perBurst = 64, maxConcurrent = 176)
            TerrainDeviceTier.LOW -> ParticleBudget(perBurst = 44, maxConcurrent = 120)
        }
    }
}

/**
 * 粒子地面锚点（不可变快照）：出生点反投影到经纬度，渲染帧按高度场采样贴地吸附坡面。
 * 锚点缺记（高程场空 / 越界采样失败）为 null，粒子退回屏幕空间积分，不崩不浮错面。
 */
data class GroundAnchor(
    val lat: Double,
    val lng: Double,
)

/**
 * 单粒墨爆桥接态：core 步进快照 [particle] + 发射活力 [energy]（活力决定寿长与初速分化，
 * 由 core `Emitter` 确定性序列产出，桥接层不再引入随机源）。
 *
 * [anchor] 地面锚点：非空时渲染帧把粒子回贴到锚点坡面，积分位移作为坡面之上的局部偏移；
 * [originX] / [originY] 为出生屏幕坐标，局部偏移 = 积分位置 − 出生点。
 */
internal data class InkParticle(
    val particle: BurstParticle,
    val energy: Double,
    val anchor: GroundAnchor?,
    val originX: Double,
    val originY: Double,
)

/**
 * 墨爆粒子控制器（app 侧渲染桥接，core/inkburst 纯内核之上的持状态薄壳）。
 *
 * 〔真实积分口径〕受力 / 位移 / 寿命全部由 core 内核逐帧推进：
 *  1. [FieldHost] 叠加确定性风场 → 近邻互斥 → 边界软回弹（只改速度 / 越界位置）；
 *  2. [EulerIntegrator] 显式欧拉推进位移，阻力走指数闭式衰减，重力只叠加垂直向；
 *  3. [Recycler] 按剩余寿命分拣存活 / 回收，不按位置或活力提前淘汰。
 * 桥接层不抄第二份积分 / 阻尼公式，只持有在场表、批次序号与已播时长。
 *
 * 〔自适应与算法优化〕并发上限由 [ParticleBudget] 按档位收口；在场表复用同一批槽位，
 * 到期粒回收后槽位留给新爆发，不在每帧新建列表；排斥近邻扫描走 core 近似口径，并发上限
 * 保证 O(n²) 配对量落在预算内——降负载靠池位复用与并发收口，不靠削单爆发粒数或砍寿命。
 *
 * 〔确定性〕种子固定、批次序号混入 LCG；无 IO、无时钟读取（时长由渲染层按帧步长喂入）。
 */
class InkBurstController(
    private var bounds: RectBounds,
    private val budget: ParticleBudget,
    private val seed: Int = DEFAULT_SEED,
) {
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

    private val field = FieldHost(
        bounds = bounds,
        wind = wind,
        repelRadius = REPEL_RADIUS_PX,
        repelStrength = REPEL_STRENGTH,
        restitution = BOUNCE_RESTITUTION,
    )

    /** 在场粒子（保序）；到期回收后槽位复用，不跨批保留悬空态。 */
    private var alive: List<InkParticle> = emptyList()

    private var batchSeq = 0
    private var elapsedMs = 0L

    /** 视口边界更新（尺寸 px）；边界非法时沿用旧边界，不构成可回弹区域。 */
    fun setBounds(width: Double, height: Double) {
        if (!width.isFinite() || !height.isFinite() || width <= 0.0 || height <= 0.0) return
        bounds = RectBounds(0.0, 0.0, width, height)
    }

    /**
     * 一批爆发：出生点 + 请求粒数；发射器按上限截断并留痕，寿命按活力确定性分化。
     * 并发闸：新批并入后超上限，先判到期最老一批离场，槽位让给新粒；不削减单批视觉。
     *
     * @param anchor 地面锚点；非空时粒子按高度场贴地吸附，积分位移作坡面局部偏移
     */
    fun spawn(ox: Double, oy: Double, requested: Int, anchor: GroundAnchor? = null) {
        val want = min(requested.coerceAtLeast(0), budget.perBurst)
        if (want == 0) return
        val result = emitter.emit(ox, oy, want, batchSeq++, FRAME_STEP_MS)
        val lifeSpan = stepSpec.maxLifeMs - stepSpec.minLifeMs
        val born = result.particles.map { e ->
            val life = stepSpec.minLifeMs + (lifeSpan * e.energy).toLong().coerceAtLeast(0L)
            InkParticle(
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
                anchor = anchor,
                originX = ox,
                originY = oy,
            )
        }
        val merged = alive + born
        alive = if (merged.size > budget.maxConcurrent) {
            merged.drop(merged.size - budget.maxConcurrent)
        } else {
            merged
        }
    }

    /** 推进一帧：风场 / 互斥 / 回弹 → 积分位移与寿命 → 回收到期粒。坏帧步长 ≤0 原样保留。 */
    fun step(dtMs: Long) {
        if (alive.isEmpty()) return
        val dt = dtMs.coerceIn(0L, MAX_FRAME_MS)
        elapsedMs += dt

        val bare = alive.map { it.particle }
        val forced = field.apply(bare, elapsedMs, dt)
        val integrated = forced.map { EulerIntegrator.integrate(it, stepSpec, dt) }
        val recycled = Recycler.recycle(integrated)

        // 存活表按 id 回填活力：回收器只按寿命分拣、顺序稳定，到期粒直接移出在场表。
        val survivingById = recycled.alive.associateBy { it.id }
        alive = alive.mapNotNull { ink ->
            survivingById[ink.particle.id]?.let { ink.copy(particle = it) }
        }
    }

    /** 在场粒子快照（供渲染层读位置 / 活力 / 寿命；不暴露可变内部表）。 */
    // 返回值 [InkParticle] 为 internal：本函数一并收窄 internal，避免 public 签名外泄 internal 类型；
    // 消费面（地形球 / 沙盘画布）均在同一 app 模块内，internal 可见性不受影响。
    internal fun aliveParticles(): List<InkParticle> = alive

    /** 是否在场为空：空则渲染层跳过墨爆绘制，不做无效遍历。 */
    fun isEmpty(): Boolean = alive.isEmpty()

    private companion object {
        /** 固定种子：同规格两批爆发可逐粒复算；不读设备熵。 */
        const val DEFAULT_SEED: Int = 0x13579

        /** 名义帧步长（ms）：发射批不入积分，仅保留帧节奏口径。 */
        const val FRAME_STEP_MS: Long = 16L

        /** 单帧步长上限（ms）：坏帧 / 掉帧步长钳到 50ms，寿命不被一帧倒扣光。 */
        const val MAX_FRAME_MS: Long = 50L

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
    }
}
