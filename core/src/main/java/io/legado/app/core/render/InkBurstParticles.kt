package io.legado.app.core.render

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin

/**
 * 墨爆粒子轨迹内核（纯 JVM，零视觉依赖，只出数值轨迹不绘图）。
 *
 * 〔干什么〕一笔落定或翻页时从触点炸开墨点群：按粒子数上限分配（上限按机型档位传入并硬
 * 截断）；初速极坐标成簇——主簇沿行笔前向成扇、散簇满圈全向；重力 + 阻尼衰减的确定性
 * 步进积分；半径随生命收缩、浓度随飞行稀释；速度泄到落地阈值以下转为静止渍点。输出每粒
 * 位置 / 半径 / 浓度 / 生命 / 渍点态；不着色、不上屏、不做图集合批（另单）。
 *
 * 〔总量上界为何必须硬截断〕每帧遍历成本 O(n)，n 同时决定上屏合批图元数；不设硬上限时
 * 触点抖动、连续翻页可在单帧灌入成百上千粒，线性放大遍历与绘制成本直接掉帧。故请求粒数
 * 超 [InkBurstParticlesConfig.maxParticles] 时只留上限内粒子，被截粒数如实上报到
 * [InkBurstOutcome.Capped.dropped]，不静默丢弃、不按比例偷缩簇。
 *
 * 〔与 W92 / W120 的分工〕[InkBleedProfile]（W92 墨迹晕染）管笔画落纸后墨在纤维里的静态
 * 渗化剖面（墨量 / 扩散半径 / 毛边 / 湿边带）；本件只管炸开墨点群运动轨迹，不回写晕染剖面、
 * 不派生湿边带。[PaperNoiseTextureContract]（W120 纸面噪声）管底子纤维 / 颗粒平铺噪声场；
 * 本件不出底纹通道、不叠光照材质。
 *
 * 〔确定性〕初速方位角 / 径向速度 / 簇内次序全由堆内 xorshift32 种子序列派生，同入参
 * （含同种子）逐粒复现；不读时钟、不持平台随机源。core 侧不 import `android.*` 与 ui 包。
 *
 * 〔边界口径·禁 null 兜底〕粒数 ≤0、dt ≤0、初速为负、阻尼越界、上限小于最小簇数、零方向、
 * 寿命非正、速度区间倒挂 → [InkBurstOutcome.Fizzled]；NaN / ±Infinity →
 * [InkBurstOutcome.InsufficientData]；超上限 → [InkBurstOutcome.Capped]；正常 →
 * [InkBurstOutcome.Burst]。不静默夹取、不裸抛、不留空白态。
 */
object InkBurstParticles {

    /**
     * 从触点发射一团墨爆并积分第一帧。
     * @param input 触点坐标 / 主方向 / 请求粒数 / 本帧时间步（秒）。
     * @param seed 确定性种子；同种子两次推演逐项相等，异种子发散。
     * @param config 上限 / 阻尼 / 重力 / 速度区间 / 衰减系数集中配置。
     */
    fun burst(
        input: BurstTrajectoryInput,
        seed: Long,
        config: InkBurstParticlesConfig = InkBurstParticlesConfig.Default,
    ): InkBurstOutcome {
        // ① 非有限值沿速度 / 位置 / 半径链污染整团轨迹，入口即记数据不足，不做数值兜底。
        if (!input.originX.isFinite() || !input.originY.isFinite() ||
            !input.directionX.isFinite() || !input.directionY.isFinite() ||
            !input.dt.isFinite() ||
            !config.damping.isFinite() || !config.gravityX.isFinite() ||
            !config.gravityY.isFinite() || !config.baseRadius.isFinite() ||
            !config.concentrationBase.isFinite() || !config.lifeSeconds.isFinite() ||
            !config.settleSpeedThreshold.isFinite()
        ) {
            return InkBurstOutcome.InsufficientData(
                reason = InkBurstParticlesInsufficientReason.NON_FINITE_INPUT,
                detail = "输入含 NaN / ±Infinity，无法推演墨爆轨迹",
            )
        }

        // ② dt ≤0：物理不可推进，显式拒入，本帧不产出粒子。
        if (input.dt <= 0.0) {
            return InkBurstOutcome.Fizzled(emptyList(), FizzleReason.TIME_STEP_NON_POSITIVE)
        }
        // ③ 请求粒数 ≤0：无可发射墨点，不凭空补一粒充数。
        if (input.requestedCount <= 0) {
            return InkBurstOutcome.Fizzled(emptyList(), FizzleReason.COUNT_NON_POSITIVE)
        }
        // ④ 初速为负：速度是位移尺度，负初速物理不成立，不就近夹到 0。
        if (config.speedMainMin < 0.0 || config.speedMainMax < 0.0 ||
            config.speedScatterMin < 0.0 || config.speedScatterMax < 0.0
        ) {
            return InkBurstOutcome.Fizzled(emptyList(), FizzleReason.NEGATIVE_INITIAL_SPEED)
        }
        // ⑤ 速度区间倒挂：下界大于上界区间为空，配置错误，拒入而不交换两端兜底。
        if (config.speedMainMin > config.speedMainMax ||
            config.speedScatterMin > config.speedScatterMax
        ) {
            return InkBurstOutcome.Fizzled(emptyList(), FizzleReason.SPEED_RANGE_REVERSED)
        }
        // ⑥ 阻尼越界：每秒保留率合法闭区间 [MIN_DAMPING, 1.0]；>1 反向加速、过小一帧泄干。
        if (config.damping < InkBurstParticlesConfig.MIN_DAMPING || config.damping > 1.0) {
            return InkBurstOutcome.Fizzled(emptyList(), FizzleReason.DAMPING_OUT_OF_RANGE)
        }
        // ⑦ 寿命非正：出生即到期，衰减链无正尺度，拒入。
        if (config.lifeSeconds <= 0.0) {
            return InkBurstOutcome.Fizzled(emptyList(), FizzleReason.LIFE_NON_POSITIVE)
        }
        // ⑧ 上限小于最小簇数：主簇 / 散簇分不出最低份额，成簇形态不成立，拒入。
        if (config.maxParticles < config.minClusterCount) {
            return InkBurstOutcome.Fizzled(emptyList(), FizzleReason.CAPACITY_BELOW_MIN_CLUSTER)
        }
        // ⑨ 零向量方向：主簇基准角无法定出，显式拒入，不静默改成随机朝向。
        if (hypot(input.directionX, input.directionY) < ZERO_VECTOR_EPS) {
            return InkBurstOutcome.Fizzled(emptyList(), FizzleReason.ZERO_DIRECTION)
        }

        // ⑩ 硬截断：超上限只留上限内粒子，被截粒数如实上报，不缩比例兜底。
        val effectiveCount = minOf(input.requestedCount, config.maxParticles)
        val dropped = input.requestedCount - effectiveCount

        val rng = DeterministicRng(seed)
        val baseAngle = atan2(input.directionY, input.directionX)
        val mainCount = splitMainCount(effectiveCount, config.mainClusterRatio)

        val born = ArrayList<MutableParticle>(effectiveCount)
        repeat(mainCount) { index -> born.add(spawnMain(index, baseAngle, input, config, rng)) }
        repeat(effectiveCount - mainCount) { offset ->
            born.add(spawnScatter(mainCount + offset, input, config, rng))
        }

        val alive = born.map { stepOne(it, input.dt, config) }.filter { it.life > 0.0 }

        // ⑪ 整团寿命耗尽：显式 Fizzled 空态，不留空快照兜底。
        if (alive.isEmpty()) {
            return InkBurstOutcome.Fizzled(emptyList(), FizzleReason.LIFE_EXHAUSTED)
        }

        val particles = alive.mapIndexed { index, p -> p.toSnapshot(index) }
        return if (dropped > 0) {
            InkBurstOutcome.Capped(particles, dropped, CappedReason.MAX_PARTICLES_TRUNCATED)
        } else {
            InkBurstOutcome.Burst(particles, FIRST_FRAME)
        }
    }

    /**
     * 对上一帧快照继续积分一步（纯函数，不持内核状态）；到期粒子剔除，整团排空落 Fizzled。
     * @param snapshot 上一帧只读快照；帧号在其上 +1。
     * @param dt 本帧时间步（秒）；必须 > 0 且有限。
     * @param config 与发射同一套阈值配置，阻尼 / 重力口径前后一致。
     */
    fun advance(
        snapshot: BurstFrameSnapshot,
        dt: Double,
        config: InkBurstParticlesConfig = InkBurstParticlesConfig.Default,
    ): InkBurstOutcome {
        // ① 非有限先于 ≤0 判定：NaN 不满足 ≤0，单独进数据不足分支。
        if (!dt.isFinite()) {
            return InkBurstOutcome.InsufficientData(
                reason = InkBurstParticlesInsufficientReason.NON_FINITE_INPUT,
                detail = "时间步含 NaN / ±Infinity，无法继续积分",
            )
        }
        if (dt <= 0.0) {
            return InkBurstOutcome.Fizzled(emptyList(), FizzleReason.TIME_STEP_NON_POSITIVE)
        }
        if (config.damping < InkBurstParticlesConfig.MIN_DAMPING || config.damping > 1.0) {
            return InkBurstOutcome.Fizzled(emptyList(), FizzleReason.DAMPING_OUT_OF_RANGE)
        }

        val alive = snapshot.particles.mapNotNull { p ->
            val stepped = stepOne(MutableParticle.fromSnapshot(p), dt, config)
            if (stepped.life > 0.0) stepped else null
        }
        if (alive.isEmpty()) {
            return InkBurstOutcome.Fizzled(emptyList(), FizzleReason.LIFE_EXHAUSTED)
        }
        val particles = alive.mapIndexed { index, p -> p.toSnapshot(index) }
        return InkBurstOutcome.Burst(particles, snapshot.frame + 1)
    }

    /** 主簇粒数：按占比取整，至少留 1 枚给散簇；总数 1 时全归主簇。 */
    private fun splitMainCount(total: Int, mainRatio: Double): Int {
        if (total <= 1) return total
        return (total * mainRatio).toInt().coerceIn(1, total - 1)
    }

    /** 主簇：基准角 ±半张角抖动，速度取主簇带；前向分量恒为正。 */
    private fun spawnMain(
        index: Int,
        baseAngle: Double,
        input: BurstTrajectoryInput,
        config: InkBurstParticlesConfig,
        rng: DeterministicRng,
    ): MutableParticle {
        val jitter = (rng.nextUnit() * 2.0 - 1.0) * config.mainSpreadRadians
        val angle = baseAngle + jitter
        val speed = config.speedMainMin +
            rng.nextUnit() * (config.speedMainMax - config.speedMainMin)
        return MutableParticle(
            index, BurstCluster.MAIN, input.originX, input.originY,
            cos(angle) * speed, sin(angle) * speed,
            config.lifeSeconds, config.lifeSeconds,
            config.baseRadius, config.concentrationBase, isStain = false,
        )
    }

    /** 散簇：方位角满圈 [0, 2π) 均匀铺，速度取散簇低速带；不绑行笔方向。 */
    private fun spawnScatter(
        index: Int,
        input: BurstTrajectoryInput,
        config: InkBurstParticlesConfig,
        rng: DeterministicRng,
    ): MutableParticle {
        val angle = rng.nextUnit() * TWO_PI
        val speed = config.speedScatterMin +
            rng.nextUnit() * (config.speedScatterMax - config.speedScatterMin)
        return MutableParticle(
            index, BurstCluster.SCATTER, input.originX, input.originY,
            cos(angle) * speed, sin(angle) * speed,
            config.lifeSeconds, config.lifeSeconds,
            config.baseRadius, config.concentrationBase, isStain = false,
        )
    }

    /**
     * 单粒子一步欧拉积分：阻尼按秒折算保留速度 → 叠加重力 → 低于落地阈值转静止渍点 →
     * 位移 → 扣寿命 → 半径 / 浓度按剩余生命比例回算。渍点不再位移、速度锁零。
     */
    private fun stepOne(p: MutableParticle, dt: Double, config: InkBurstParticlesConfig): MutableParticle {
        // 已落地渍点：位置冻结，只随生命收淡浓度，不再受重力与阻尼影响。
        if (p.isStain) {
            p.life -= dt
            applyLifeScale(p, config)
            return p
        }

        val retain = config.damping.pow(dt)
        p.vx = p.vx * retain + config.gravityX * dt
        p.vy = p.vy * retain + config.gravityY * dt

        if (hypot(p.vx, p.vy) <= config.settleSpeedThreshold) {
            // 落地留渍：速度泄到阈值以下转静止墨渍，位置停当前点，速度锁零。
            p.vx = 0.0
            p.vy = 0.0
            p.isStain = true
        } else {
            p.x += p.vx * dt
            p.y += p.vy * dt
        }

        p.life -= dt
        applyLifeScale(p, config)
        return p
    }

    /** 半径随生命收缩、浓度随飞行稀释；生命比例 ∈ [0,1]，两项夹回非负区间。 */
    private fun applyLifeScale(p: MutableParticle, config: InkBurstParticlesConfig) {
        val ratio = if (p.maxLife > 0.0) (p.life / p.maxLife).coerceIn(0.0, 1.0) else 0.0
        // 半径：新生取基准半径，将尽时收到最小比例，不缩成 0 留白芯。
        p.radius = config.baseRadius *
            (config.radiusMinRatio + (1.0 - config.radiusMinRatio) * ratio)
        // 浓度：飞行越久越淡；渍点保留残余墨色，不随飞散粒稀释到透明。
        val dilution = ratio.pow(config.concentrationDecay)
        val residual = if (p.isStain) config.stainConcentrationResidual else 1.0
        p.concentration = (config.concentrationBase * dilution * residual).coerceIn(0.0, 1.0)
    }

    // ─────────────────────────── 确定性伪随机 ───────────────────────────

    /** 堆内 xorshift32；只要求序列确定可复现，不要求密码学强度（同 W92 / W120 口径）。 */
    private class DeterministicRng(seed: Long) {
        private var state: Long = seed and RNG_STATE_MASK

        fun nextUnit(): Double {
            var s = state
            s = s xor (s shl 13)
            s = s xor (s ushr 17)
            s = s xor (s shl 5)
            s = s and RNG_STATE_MASK
            // 状态撞 0 会永久卡死，复位非零初态，保证序列永远可推进。
            if (s == 0L) s = RNG_RESET_NONZERO
            state = s
            return s.toDouble() / (RNG_STATE_MASK.toDouble() + 1.0)
        }
    }

    /** 池内可变粒子；仅内核持有，对外只暴露 [BurstParticle] 只读快照。 */
    private class MutableParticle(
        val index: Int, val cluster: BurstCluster,
        var x: Double, var y: Double, var vx: Double, var vy: Double,
        var life: Double, val maxLife: Double,
        var radius: Double, var concentration: Double, var isStain: Boolean,
    ) {
        /** 复原为只读快照；advance 是纯函数，副本不回写上层快照。 */
        fun toSnapshot(snapshotIndex: Int): BurstParticle = BurstParticle(
            index = snapshotIndex,
            cluster = cluster,
            x = x, y = y, vx = vx, vy = vy,
            speed = hypot(vx, vy),
            radius = radius,
            concentration = concentration,
            life = life,
            lifeRatio = if (maxLife > 0.0) (life / maxLife).coerceIn(0.0, 1.0) else 0.0,
            isStain = isStain,
        )

        companion object {
            /** 从快照复原可变粒子；maxLife 由 life 与 lifeRatio 反推，比例下限防除零。 */
            fun fromSnapshot(p: BurstParticle): MutableParticle = MutableParticle(
                index = p.index,
                cluster = p.cluster,
                x = p.x, y = p.y, vx = p.vx, vy = p.vy,
                life = p.life,
                maxLife = p.life / p.lifeRatio.coerceAtLeast(MIN_LIFE_RATIO),
                radius = p.radius,
                concentration = p.concentration,
                isStain = p.isStain,
            )
        }
    }

    private companion object {
        /** 两轮圆周角；散簇方位角满圈铺，不绑行笔方向。 */
        const val TWO_PI: Double = 2.0 * PI
        /** 首帧帧号：burst 快照帧号固定 1，advance 在此之上递增。 */
        const val FIRST_FRAME: Int = 1
        /** 零向量判定阈值：避开浮点噪声误判。 */
        const val ZERO_VECTOR_EPS: Double = 1e-9
        /** 寿命比例下限：复原 maxLife 时防除零。 */
        const val MIN_LIFE_RATIO: Double = 1e-9
        const val RNG_STATE_MASK: Long = 0xFFFFFFFFL
        const val RNG_RESET_NONZERO: Long = 0x9E3779B9L
    }
}

/**
 * 一次墨爆的发射输入（不可变；坐标系单位由接线层约定，内核不解释像素 / 逻辑单位）。
 * @param requestedCount 请求发射粒数；超上限硬截断并上报 dropped。
 * @param dt 本帧时间步（秒）；必须 > 0 且有限。
 */
data class BurstTrajectoryInput(
    val originX: Double,
    val originY: Double,
    val directionX: Double,
    val directionY: Double,
    val requestedCount: Int,
    val dt: Double,
)

/** 粒子簇别：主簇沿前向成扇，散簇满圈全向；供上层按簇别分层摆放墨色 / 尺寸。 */
enum class BurstCluster {
    /** 主簇：沿主方向前向成扇，速度偏高，构成墨爆主干。 */
    MAIN,

    /** 散簇：满圈全向低速飞溅，构成外缘碎墨。 */
    SCATTER,
}

/**
 * 单名粒子只读快照：位置 / 速度 / 半径 / 浓度 / 生命 / 渍点态全只读，上层拿不到可变引用。
 * @param life 剩余寿命（秒）；≤0 的粒子已被剔除，不出现在快照里。
 * @param lifeRatio 剩余寿命占初始寿命比例 ∈ [0,1]。
 * @param isStain 是否已落地留渍；渍点位置冻结、速度锁零，只随生命收淡。
 */
data class BurstParticle(
    val index: Int,
    val cluster: BurstCluster,
    val x: Double,
    val y: Double,
    val vx: Double,
    val vy: Double,
    val speed: Double,
    val radius: Double,
    val concentration: Double,
    val life: Double,
    val lifeRatio: Double,
    val isStain: Boolean,
)

/** 一帧只读快照：帧号 + 全体存活粒子；advance 以本快照为纯输入继续积分。 */
data class BurstFrameSnapshot(
    val frame: Int,
    val particles: List<BurstParticle>,
)

/**
 * 墨爆轨迹参数与阈值集中配置；阈值 / 系数钉在这一处，函数体不散落魔法数，调参只动本类。
 */
data class InkBurstParticlesConfig(
    /** 粒子总量上限（机型档位硬天花板）；超即截断，防单帧遍历与上屏合批掉帧。 */
    val maxParticles: Int = DEFAULT_MAX_PARTICLES,
    /** 最小簇数：上限低于此值成簇形态不成立，整团拒入。 */
    val minClusterCount: Int = DEFAULT_MIN_CLUSTER_COUNT,
    /** 主簇占比 ∈ [0,1]；其余归散簇，主簇 / 散簇至少各 1 枚。 */
    val mainClusterRatio: Double = DEFAULT_MAIN_RATIO,
    /** 主簇半张角（弧度）；主簇方位角落在基准角 ±本值内。 */
    val mainSpreadRadians: Double = DEFAULT_MAIN_SPREAD,
    /** 主簇初速区间下界（坐标单位 / 秒）。 */
    val speedMainMin: Double = DEFAULT_MAIN_SPEED_MIN,
    /** 主簇初速区间上界。 */
    val speedMainMax: Double = DEFAULT_MAIN_SPEED_MAX,
    /** 散簇初速区间下界。 */
    val speedScatterMin: Double = DEFAULT_SCATTER_SPEED_MIN,
    /** 散簇初速区间上界。 */
    val speedScatterMax: Double = DEFAULT_SCATTER_SPEED_MAX,
    /** 重力 x 分量（坐标单位 / 秒²）；横向墨爆一般置 0。 */
    val gravityX: Double = DEFAULT_GRAVITY_X,
    /** 重力 y 分量（坐标单位 / 秒²）；正值向下沉墨，接上层坐标系正负约定。 */
    val gravityY: Double = DEFAULT_GRAVITY_Y,
    /** 速度每秒保留率（阻尼），合法闭区间 [MIN_DAMPING, 1.0]；越小减速越快。 */
    val damping: Double = DEFAULT_DAMPING,
    /** 单粒寿命（秒）；到期粒子剔除出快照。 */
    val lifeSeconds: Double = DEFAULT_LIFE_SECONDS,
    /** 出生基准半径（坐标单位）；随生命收缩。 */
    val baseRadius: Double = DEFAULT_BASE_RADIUS,
    /** 半径最小比例：将尽时半径 = 基准半径 × 本值，不留缩成 0 的空芯。 */
    val radiusMinRatio: Double = DEFAULT_RADIUS_MIN_RATIO,
    /** 出生浓度 ∈ [0,1]；随飞行稀释。 */
    val concentrationBase: Double = DEFAULT_CONCENTRATION_BASE,
    /** 浓度稀释指数：剩余生命比例的本值次幂，越大稀释越快。 */
    val concentrationDecay: Double = DEFAULT_CONCENTRATION_DECAY,
    /** 落地速率阈值（坐标单位 / 秒）；速率 ≤ 本值转静止渍点。 */
    val settleSpeedThreshold: Double = DEFAULT_SETTLE_SPEED,
    /** 渍点残余浓度比例：落地后保留的墨色占出生浓度比例，不稀释到透明。 */
    val stainConcentrationResidual: Double = DEFAULT_STAIN_RESIDUAL,
) {
    companion object {
        /** 默认配置实例；单测与接线层可调参 copy 后传入。 */
        val Default: InkBurstParticlesConfig = InkBurstParticlesConfig()

        /** 阻尼合法下界：小于此值一帧内速度泄干，减速曲线失去层次。 */
        const val MIN_DAMPING: Double = 0.05

        const val DEFAULT_MAX_PARTICLES: Int = 96
        const val DEFAULT_MIN_CLUSTER_COUNT: Int = 2
        const val DEFAULT_MAIN_RATIO: Double = 0.6
        const val DEFAULT_MAIN_SPREAD: Double = 0.6
        const val DEFAULT_MAIN_SPEED_MIN: Double = 28.0
        const val DEFAULT_MAIN_SPEED_MAX: Double = 64.0
        const val DEFAULT_SCATTER_SPEED_MIN: Double = 8.0
        const val DEFAULT_SCATTER_SPEED_MAX: Double = 30.0
        const val DEFAULT_GRAVITY_X: Double = 0.0
        const val DEFAULT_GRAVITY_Y: Double = 22.0
        const val DEFAULT_DAMPING: Double = 0.90
        const val DEFAULT_LIFE_SECONDS: Double = 0.9
        const val DEFAULT_BASE_RADIUS: Double = 3.2
        const val DEFAULT_RADIUS_MIN_RATIO: Double = 0.35
        const val DEFAULT_CONCENTRATION_BASE: Double = 0.85
        const val DEFAULT_CONCENTRATION_DECAY: Double = 1.0
        const val DEFAULT_SETTLE_SPEED: Double = 6.0
        const val DEFAULT_STAIN_RESIDUAL: Double = 0.45
    }
}

/**
 * 墨爆推演结果（sealed 四态）：正常成爆 / 超上限截断 / 受理失败或整团耗尽 / 数据不足；
 * 禁 null、禁裸抛，每个边界态都带可读理由。
 */
sealed class InkBurstOutcome {

    /** 正常成爆：附本帧只读粒子列表与帧号。 */
    data class Burst(
        val particles: List<BurstParticle>,
        val frame: Int,
    ) : InkBurstOutcome()

    /** 超上限硬截断：[particles] 为上限内粒子，[dropped] 为被截粒数，[reason] 说明成因。 */
    data class Capped(
        val particles: List<BurstParticle>,
        val dropped: Int,
        val reason: CappedReason,
    ) : InkBurstOutcome()

    /** 受理失败或整团耗尽：[particles] 为空占位，[reason] 说明成因；上层不得消费占位数值。 */
    data class Fizzled(
        val particles: List<BurstParticle>,
        val reason: FizzleReason,
    ) : InkBurstOutcome()

    /** 数据不足：输入含 NaN / ±Infinity，无法参与数值计算；补有限值后重算。 */
    data class InsufficientData(
        val reason: InkBurstParticlesInsufficientReason,
        val detail: String,
    ) : InkBurstOutcome()
}

/** 截断原因枚举；目前只有超上限一档，预留按机型档位分层截断扩展。 */
enum class CappedReason {
    /** 请求粒数超配置上限，硬截断到上限内，被截粒数进 dropped。 */
    MAX_PARTICLES_TRUNCATED,
}

/** 拒入 / 耗尽原因枚举（纯 JVM，无平台类型）；每条对应一条独立校验分支。 */
enum class FizzleReason {
    /** 时间步为 0 或负值，物理不可推进。 */ TIME_STEP_NON_POSITIVE,
    /** 请求粒数 ≤ 0，没有可发射墨点。 */ COUNT_NON_POSITIVE,
    /** 初速区间下界 / 上界为负，速度尺度不成立。 */ NEGATIVE_INITIAL_SPEED,
    /** 速度区间下界大于上界，区间为空。 */ SPEED_RANGE_REVERSED,
    /** 阻尼落在 [MIN_DAMPING, 1.0] 闭区间之外。 */ DAMPING_OUT_OF_RANGE,
    /** 单粒寿命 ≤ 0，出生即到期。 */ LIFE_NON_POSITIVE,
    /** 粒子上限小于最小簇数，主簇 / 散簇分不出最低份额。 */ CAPACITY_BELOW_MIN_CLUSTER,
    /** 主方向为零向量，无法定主簇基准角。 */ ZERO_DIRECTION,
    /** 整团寿命耗尽，快照内无存活粒子。 */ LIFE_EXHAUSTED,
}

/** 数据不足原因枚举；与拒入区分：输入类型合法但值不可参与数值计算。 */
enum class InkBurstParticlesInsufficientReason {
    /** 坐标 / 方向 / 时间步 / 配置项含 NaN 或 ±Infinity。 */
    NON_FINITE_INPUT,
}
