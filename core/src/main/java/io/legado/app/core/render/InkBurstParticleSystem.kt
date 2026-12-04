package io.legado.app.core.render

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin

/**
 * 墨爆粒子系统内核（纯 JVM，零视觉依赖）。
 *
 * 归属理由：墨滴坠落 / 转场碎墨 / 气泡爆墨的位置、速度、寿命、尺寸与淘汰策略，全是
 * 只吃 Double 标量与二维向量的纯物理推演；粒子上不上屏、用什么墨色与辉光绘制，一律
 * 不在本文件（与渲染层的接线另单）。core 侧不 import android.* 与 ui.*，可被纯 JVM
 * 单测逐帧钉死。
 *
 * 确定性：全程不持 `kotlin.random.Random` / `java.util.Random`；散布角度、速度、寿命、
 * 尺寸全部由构造种子驱动的堆内 xorshift 序列派生，同一种子两次跑逐帧快照一致。
 *
 * 边界口径（对齐 core 纯净约定：禁 null、禁裸抛，非法输入进 sealed 结果）：
 *  - 时间步 0 / 负 / 非有限 → [InkBurstStepResult.Rejected]，现存粒子不被改动；
 *  - 容量 0 → Rejected(CAPACITY_ZERO)；
 *  - 发射参数含 NaN / ±Infinity、负寿命、非法速度 / 尺寸区间、非法张角、负批次、
 *    超单批上限、零向量方向 → 逐条对应 Rejected 原因；
 *  - 池空且本帧无发射 → [InkBurstStepResult.Idle]；
 *  - 容量不足按显式策略淘汰最旧 / 最远粒子，淘汰数与新发射数进
 *    [InkBurstStepResult.Saturated]，不静默丢弃。
 */
class InkBurstParticleSystem(
    private val seed: Long,
    private val config: InkBurstConfig = InkBurstConfig.Default,
) {

    /** 存活粒子池；发射 / 到期回收 / 淘汰都在这一个列表上做，快照时刻才复制成只读数据。 */
    private val pool = ArrayList<Particle>()

    /** xorshift 当前状态；私有可变，外部无法篡改序列走向。 */
    private var rngState: Long = seed and RNG_STATE_MASK

    /** 下一个粒子 id；单调递增，仅作回显身份，不复用旧 id（便于上层按身份回填）。 */
    private var nextId: Int = 1

    /** 发射次序计数器；同批粒子按出生先后排序，OLDEST 淘汰策略以此为准。 */
    private var birthOrder: Long = 0L

    /** 已推进帧数；只进快照做时序回显，不参与物理计算。 */
    private var frame: Int = 0

    /**
     * 推进一帧：先校验时间步与配置，再校验本批发射参数，随后积分现存粒子、按容量策略
     * 接纳新粒子，最后产出只读快照。校验失败直接返回 Rejected，池内现状保持原样
     * （不半发射、不先积分再拒）。
     *
     * @param dt 本帧时间步（秒）；必须 > 0 且有限。
     * @param burst 本帧发射参数；null 表示本帧只推进不发射。
     */
    fun step(dt: Double, burst: InkBurstSpec? = null): InkBurstStepResult {
        // ① 时间步：0 / 负 / 非有限都无法推进物理，入口即拒；现存粒子一律不动。
        if (!dt.isFinite() || dt <= 0.0) {
            return InkBurstStepResult.Rejected(InkBurstSystemRejectionReason.TIME_STEP_INVALID)
        }

        // ② 容量为 0：池子物理上不可存放任何粒子，先于发射参数判定拒入。
        if (config.capacity <= 0) {
            return InkBurstStepResult.Rejected(InkBurstSystemRejectionReason.CAPACITY_ZERO)
        }

        // ③ 发射参数校验：任一非法整批拒入，避免半批发射留下不可解释的中间态。
        if (burst != null) {
            validateSpec(burst)?.let { reason ->
                return InkBurstStepResult.Rejected(reason)
            }
        }

        // ④ 积分现存粒子：阻尼保留速度、叠加重力、按步长位移、扣寿命，到期即回收。
        integrate(dt)

        // ⑤ 接纳新粒子：容量不足时按显式策略先淘汰再入池，淘汰数如实上报。
        var emitted = 0
        var dropped = 0
        if (burst != null && burst.count > 0) {
            val evicted = admit(burst)
            emitted = burst.count
            dropped = evicted
        }

        val snapshot = takeSnapshot()
        return when {
            // 池空且本帧没有有效发射：无事可做，Idle 是显式空态，不产出空快照兜底。
            pool.isEmpty() && (burst == null || burst.count == 0) -> InkBurstStepResult.Idle
            // 本帧发生过显式淘汰：Saturated 同时交代发射数与淘汰数。
            dropped > 0 -> InkBurstStepResult.Saturated(emitted, dropped, snapshot)
            else -> InkBurstStepResult.Advanced(snapshot)
        }
    }

    // ─────────────────────────── 发射参数校验 ───────────────────────────

    /** 校验一批发射参数；返回 null 表示合法，否则返回对应拒入原因。分支逐条独立，不合并兜底。 */
    private fun validateSpec(spec: InkBurstSpec): InkBurstSystemRejectionReason? {
        with(spec) {
            // 非有限值会沿速度 / 位置链污染整池，入口即拒。
            if (!originX.isFinite() || !originY.isFinite() ||
                !directionX.isFinite() || !directionY.isFinite() ||
                !spreadRadians.isFinite() ||
                !speedMin.isFinite() || !speedMax.isFinite() ||
                !lifeMinSeconds.isFinite() || !lifeMaxSeconds.isFinite() ||
                !sizeMin.isFinite() || !sizeMax.isFinite()
            ) {
                return InkBurstSystemRejectionReason.NON_FINITE_INPUT
            }
            // 负寿命会让粒子出生即到期，语义上不成立。
            if (lifeMinSeconds < 0.0 || lifeMaxSeconds < 0.0) {
                return InkBurstSystemRejectionReason.NEGATIVE_LIFETIME
            }
            // 尺寸区间下界不得为负，且不得倒挂。
            if (sizeMin < 0.0 || sizeMax < 0.0 || sizeMin > sizeMax) {
                return InkBurstSystemRejectionReason.INVALID_SIZE_RANGE
            }
            // 速度区间不得为负，且不得倒挂。
            if (speedMin < 0.0 || speedMax < 0.0 || speedMin > speedMax) {
                return InkBurstSystemRejectionReason.INVALID_SPEED_RANGE
            }
            // 张角 ∈ [0, π]：超过半周扇形在二维爆墨里没有可解释的方向。
            if (spreadRadians < 0.0 || spreadRadians > PI) {
                return InkBurstSystemRejectionReason.INVALID_SPREAD
            }
            // 批次为负是调用方计数错误；0 批次走 Idle 口径，不在此拒。
            if (count < 0) {
                return InkBurstSystemRejectionReason.INVALID_BATCH_COUNT
            }
            // 超单批上限：一次性灌爆池子既压垮帧预算又让淘汰策略失真，整批拒入。
            if (count > config.maxBatch) {
                return InkBurstSystemRejectionReason.BATCH_OVERSIZED
            }
            // 零向量方向无法定出基准角，按显式分支拒入，不静默改成随机朝向。
            if (hypot(directionX, directionY) < ZERO_VECTOR_EPS) {
                return InkBurstSystemRejectionReason.ZERO_DIRECTION
            }
        }
        return null
    }

    // ─────────────────────────── 积分与回收 ───────────────────────────

    /** 对现存粒子做一步欧拉积分；寿命耗尽或坐标 / 速度失有限的粒子当场回收。 */
    private fun integrate(dt: Double) {
        // 阻尼按秒折算到本帧：保留率^dt，帧率波动下衰减节奏一致。
        val retain = config.damping.pow(dt)
        val gravityX = config.gravityX * dt
        val gravityY = config.gravityY * dt
        val iterator = pool.iterator()
        while (iterator.hasNext()) {
            val p = iterator.next()
            p.vx = p.vx * retain + gravityX
            p.vy = p.vy * retain + gravityY
            p.x += p.vx * dt
            p.y += p.vy * dt
            p.life -= dt
            // 失有限（理论上入口已拦，这里是二阶防线）与到期都走同一条回收路径，不把坏值传进下一帧。
            if (p.life <= 0.0 ||
                !p.x.isFinite() || !p.y.isFinite() ||
                !p.vx.isFinite() || !p.vy.isFinite()
            ) {
                iterator.remove()
            }
        }
    }

    // ─────────────────────────── 发射与淘汰 ───────────────────────────

    /**
     * 接纳一整批新粒子。池满时先按配置策略淘汰，直到腾出空位；返回被淘汰的粒子数。
     * 淘汰是显式策略（最旧 / 最远），不是列表尾部静默丢弃。
     */
    private fun admit(spec: InkBurstSpec): Int {
        var evicted = 0
        while (pool.size + spec.count > config.capacity) {
            evictOne(spec)
            evicted += 1
        }
        repeat(spec.count) { spawnOne(spec) }
        return evicted
    }

    /** 淘汰一名受害者：OLDEST 取出生次序最早者，FARTHEST 取距本次爆墨原点最远者。 */
    private fun evictOne(spec: InkBurstSpec) {
        val victim = when (config.eviction) {
            EvictionPolicy.OLDEST -> pool.minByOrNull { it.birthOrder }
            EvictionPolicy.FARTHEST -> pool.maxByOrNull {
                hypot(it.x - spec.originX, it.y - spec.originY)
            }
        }
        // 能进到淘汰分支说明池非空；取不到受害者属于内部不变量破裂，宁可移除该名也不静默跳过。
        victim?.let { pool.remove(it) }
    }

    /** 按种子序列派生一名粒子：基准角加张角抖动，速度 / 寿命 / 尺寸在区间内均匀铺排。 */
    private fun spawnOne(spec: InkBurstSpec) {
        val baseAngle = atan2(spec.directionY, spec.directionX)
        val jitter = (nextUnit() * 2.0 - 1.0) * spec.spreadRadians
        val angle = baseAngle + jitter
        val speed = spec.speedMin + nextUnit() * (spec.speedMax - spec.speedMin)
        val life = spec.lifeMinSeconds + nextUnit() * (spec.lifeMaxSeconds - spec.lifeMinSeconds)
        val size = spec.sizeMin + nextUnit() * (spec.sizeMax - spec.sizeMin)
        pool.add(
            Particle(
                id = nextId++,
                x = spec.originX,
                y = spec.originY,
                vx = cos(angle) * speed,
                vy = sin(angle) * speed,
                life = life,
                maxLife = life,
                size = size,
                birthOrder = birthOrder++,
            )
        )
    }

    // ─────────────────────────── 确定性伪随机 ───────────────────────────

    /** 取 [0,1) 内一个伪随机数；xorshift32 只要求序列确定，不要求密码学强度。 */
    private fun nextUnit(): Double {
        var s = rngState
        s = s xor (s shl 13)
        s = s xor (s ushr 17)
        s = s xor (s shl 5)
        s = s and RNG_STATE_MASK
        // xorshift 状态撞到 0 会永久卡死，复位到非零初态，保证序列永远可推进。
        if (s == 0L) s = RNG_RESET_NONZERO
        rngState = s
        return s.toDouble() / (RNG_STATE_MASK.toDouble() + 1.0)
    }

    // ─────────────────────────── 只读快照 ───────────────────────────

    /** 把池内活粒子复制成不可变快照；快照列表与标量均为只读，上层拿不到池内可变引用。 */
    private fun takeSnapshot(): InkBurstSnapshot {
        frame += 1
        val particles = pool.map { p ->
            ParticleSnapshot(
                id = p.id,
                x = p.x,
                y = p.y,
                vx = p.vx,
                vy = p.vy,
                lifeRatio = lifeRatio(p),
                size = p.size,
            )
        }
        return InkBurstSnapshot(
            frame = frame,
            aliveCount = particles.size,
            particles = particles,
        )
    }

    /** 剩余寿命占初始寿命比例，∈ [0,1]；初始寿命为 0 的退化粒子比例记 0。 */
    private fun lifeRatio(p: Particle): Double {
        if (p.maxLife <= 0.0) return 0.0
        return (p.life / p.maxLife).coerceIn(0.0, 1.0)
    }

    /** 池内可变粒子；仅内核持有，对外只暴露 [ParticleSnapshot]。 */
    private class Particle(
        val id: Int,
        var x: Double,
        var y: Double,
        var vx: Double,
        var vy: Double,
        var life: Double,
        val maxLife: Double,
        val size: Double,
        val birthOrder: Long,
    )

    /** 零向量判定阈值：方向分量平方和小于此值按零向量处理，避开浮点噪声误判。 */
    private companion object {
        const val ZERO_VECTOR_EPS: Double = 1e-9
        const val RNG_STATE_MASK: Long = 0xFFFFFFFFL
        const val RNG_RESET_NONZERO: Long = 0x9E3779B9L
    }
}

/**
 * 一批墨爆的发射参数（不可变；id 不进内核，内核按池内下标与次序管理身份）。
 *
 * @param originX 爆墨原点 x 坐标（内核坐标系，单位由接线层约定，内核不解释像素 / 逻辑单位）。
 * @param originY 爆墨原点 y 坐标。
 * @param directionX 主方向 x 分量；不必归一化，基准角由 atan2 取。
 * @param directionY 主方向 y 分量。
 * @param spreadRadians 半张角（弧度）；0 表示全体同向，π 表示全周散出。
 * @param count 本批发射粒数；0 批次按无发射处理，负数拒入。
 * @param speedMin 速度区间下界（坐标单位 / 秒）。
 * @param speedMax 速度区间上界。
 * @param lifeMinSeconds 寿命区间下界（秒）。
 * @param lifeMaxSeconds 寿命区间上界。
 * @param sizeMin 尺寸区间下界（尺寸语义由接线层约定，内核只保留数值）。
 * @param sizeMax 尺寸区间上界。
 */
data class InkBurstSpec(
    val originX: Double,
    val originY: Double,
    val directionX: Double,
    val directionY: Double,
    val spreadRadians: Double,
    val count: Int,
    val speedMin: Double,
    val speedMax: Double,
    val lifeMinSeconds: Double,
    val lifeMaxSeconds: Double,
    val sizeMin: Double,
    val sizeMax: Double,
)

/**
 * 粒子系统参数与阈值集中配置。阈值 / 系数全部钉在这一处，函数体内不散落魔法数；
 * 调参只动本类，不碰积分与淘汰逻辑。
 */
data class InkBurstConfig(
    /** 存活粒子容量上限；达到上限后新批次按淘汰策略腾位。 */
    val capacity: Int = DEFAULT_CAPACITY,
    /** 速度每秒保留率（阻尼），∈ (0,1]；越小衰减越快，但爆墨初速也泄得越快。 */
    val damping: Double = DEFAULT_DAMPING,
    /** 重力 x 分量（坐标单位 / 秒²）；横向墨爆一般置 0。 */
    val gravityX: Double = DEFAULT_GRAVITY_X,
    /** 重力 y 分量（坐标单位 / 秒²）；正值向下沉墨，接上层坐标系正负约定。 */
    val gravityY: Double = DEFAULT_GRAVITY_Y,
    /** 单批发射粒数上限；超过即整批拒入，避免一帧灌爆帧预算。 */
    val maxBatch: Int = DEFAULT_MAX_BATCH,
    /** 容量不足时的淘汰策略；必须显式二选一，不允许静默丢弃。 */
    val eviction: EvictionPolicy = EvictionPolicy.OLDEST,
) {
    companion object {
        /** 默认配置实例；单测与接线层可调参 copy 后传入。 */
        val Default: InkBurstConfig = InkBurstConfig()

        /** 128 粒对齐启动动画 ≤140 粒的帧预算上限，留头部分量给同屏其它粒子场。 */
        const val DEFAULT_CAPACITY: Int = 128
        const val DEFAULT_DAMPING: Double = 0.92
        const val DEFAULT_GRAVITY_X: Double = 0.0
        const val DEFAULT_GRAVITY_Y: Double = 24.0
        const val DEFAULT_MAX_BATCH: Int = 256
    }
}

/** 容量淘汰策略枚举；纯 JVM，无平台类型。 */
enum class EvictionPolicy {
    /** 淘汰出生次序最早的粒子：新墨顶掉陈墨，适合转场碎墨。 */
    OLDEST,

    /** 淘汰距本次爆墨原点最远的粒子：近处聚拢成墨团，远处散墨让位。 */
    FARTHEST,
}

/** 单名活粒子的只读快照；上层按身份回填 / 绘制，拿不到内核可变状态。 */
data class ParticleSnapshot(
    val id: Int,
    val x: Double,
    val y: Double,
    val vx: Double,
    val vy: Double,
    /** 剩余寿命占初始寿命比例，∈ [0,1]；上层可据此做墨色 / 尺寸淡出。 */
    val lifeRatio: Double,
    val size: Double,
)

/** 一帧只读快照：帧号 + 存活数 + 全体活粒子。 */
data class InkBurstSnapshot(
    val frame: Int,
    val aliveCount: Int,
    val particles: List<ParticleSnapshot>,
)

/**
 * 单步结果（sealed）：四种出口一一对应一条边界分支，禁 null、禁裸抛。
 */
sealed class InkBurstStepResult {

    /** 正常推进：池内有活粒子，附本帧只读快照。 */
    data class Advanced(val snapshot: InkBurstSnapshot) : InkBurstStepResult()

    /** 容量饱和：本帧新接纳 emitted 粒，按策略淘汰 dropped 粒；附本帧快照。 */
    data class Saturated(
        val emitted: Int,
        val dropped: Int,
        val snapshot: InkBurstSnapshot,
    ) : InkBurstStepResult()

    /** 入口拒入：输入非法，池内现状未被改动；reason 说明拒入原因。 */
    data class Rejected(val reason: InkBurstSystemRejectionReason) : InkBurstStepResult()

    /** 空池且本帧无有效发射：显式空态，不产出空快照兜底。 */
    object Idle : InkBurstStepResult()
}

/** 拒入原因枚举（纯 JVM，无平台类型）；每条对应一条独立校验分支。 */
enum class InkBurstSystemRejectionReason {
    /** 时间步为 0、负值或 NaN / ±Infinity。 */
    TIME_STEP_INVALID,

    /** 配置容量上限为 0，池子不可存放任何粒子。 */
    CAPACITY_ZERO,

    /** 坐标 / 方向 / 区间任一输入含 NaN 或 ±Infinity。 */
    NON_FINITE_INPUT,

    /** 寿命区间下界 / 上界为负。 */
    NEGATIVE_LIFETIME,

    /** 尺寸区间为负或下界大于上界。 */
    INVALID_SIZE_RANGE,

    /** 速度区间为负或下界大于上界。 */
    INVALID_SPEED_RANGE,

    /** 张角不在 [0, π] 内。 */
    INVALID_SPREAD,

    /** 批次粒数为负。 */
    INVALID_BATCH_COUNT,

    /** 批次粒数超过配置单批上限。 */
    BATCH_OVERSIZED,

    /** 发射方向为零向量，无法定基准角。 */
    ZERO_DIRECTION,
}
